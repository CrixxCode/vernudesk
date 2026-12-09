package com.vernudesk.identity.internal;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.vernudesk.TestDatabase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Email and password sign-in with a server-side session and CSRF protection (VD-S1-05, ADR-0005). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class AuthenticationIntegrationTests {

	private static final String PASSWORD = "correct horse battery staple";
	private static final String INVALID_CREDENTIALS = "Invalid email or password.";

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Value("${local.server.port}")
	private int port;

	// --- Sign-in -----------------------------------------------------------------------------

	@Test
	void signInReturnsTheAccountAndStoresItInTheSession() throws Exception {
		var account = createAccount("ACTIVE", PASSWORD);

		var result = mockMvc.perform(login(account.email(), PASSWORD))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(account.id().toString()))
			.andExpect(jsonPath("$.email").value(account.email()))
			.andExpect(jsonPath("$.displayName").value("Test account"))
			.andReturn();

		var session = sessionOf(result);
		mockMvc.perform(get("/api/auth/me").session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(account.id().toString()));
	}

	@Test
	void signInNormalizesTheEmail() throws Exception {
		var account = createAccount("ACTIVE", PASSWORD);

		mockMvc.perform(login("  " + account.email().toUpperCase() + " ", PASSWORD)).andExpect(status().isOk());
	}

	@Test
	void signInChangesTheSessionId() throws Exception {
		var account = createAccount("ACTIVE", PASSWORD);
		var session = new MockHttpSession();
		var idBefore = session.getId();

		// The browser presents the existing session through its cookie, as a fixation attacker would.
		var result = mockMvc.perform(login(account.email(), PASSWORD).session(session).with(request -> {
			request.setRequestedSessionId(idBefore);
			request.setRequestedSessionIdFromCookie(true);
			return request;
		}))
			.andExpect(status().isOk())
			.andReturn();

		assertNotEquals(idBefore, result.getRequest().getSession(false).getId());
	}

	@Test
	void rejectedSignInsAllLookTheSameAndCreateNoSession() throws Exception {
		var active = createAccount("ACTIVE", PASSWORD);
		var disabled = createAccount("DISABLED", PASSWORD);
		var withoutPassword = createAccount("ACTIVE", null);

		var attempts = List.of(
				login(active.email(), "wrong password"),
				login("nobody-" + UUID.randomUUID() + "@example.com", PASSWORD),
				login(disabled.email(), PASSWORD),
				login(withoutPassword.email(), PASSWORD),
				login(active.email(), "x".repeat(73)));

		for (var attempt : attempts) {
			var result = mockMvc.perform(attempt)
				.andExpect(status().isUnauthorized())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.detail").value(INVALID_CREDENTIALS))
				.andReturn();
			assertNull(result.getRequest().getSession(false));
		}
	}

	@Test
	void signInWithoutCsrfTokenIsForbidden() throws Exception {
		var account = createAccount("ACTIVE", PASSWORD);

		var result = mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content(loginBody(account.email(), PASSWORD)))
			.andExpect(status().isForbidden())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andReturn();

		assertNull(result.getRequest().getSession(false));
	}

	@Test
	void invalidSignInRequestIsABadRequest() throws Exception {
		mockMvc.perform(post("/api/auth/login").with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"\",\"password\":\"\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
	}

	// --- Access without a session ------------------------------------------------------------

	@Test
	void apiRequiresAuthenticationAndAnswersWithProblemDetails() throws Exception {
		for (var path : List.of("/api/auth/me", "/api/organizations")) {
			mockMvc.perform(get(path))
				.andExpect(status().isUnauthorized())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
		}
	}

	@Test
	void pathsOutsideTheApiAreDeniedByDefault() throws Exception {
		var account = createAccount("ACTIVE", PASSWORD);
		var session = sessionOf(mockMvc.perform(login(account.email(), PASSWORD)).andReturn());

		mockMvc.perform(get("/actuator/env").session(session)).andExpect(status().isForbidden());
	}

	// --- Sign-out ----------------------------------------------------------------------------

	@Test
	void signOutInvalidatesTheSession() throws Exception {
		var account = createAccount("ACTIVE", PASSWORD);
		var session = sessionOf(mockMvc.perform(login(account.email(), PASSWORD)).andReturn());

		mockMvc.perform(post("/api/auth/logout").with(csrf()).session(session)).andExpect(status().isNoContent());

		assertTrue(session.isInvalid());
		mockMvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
	}

	@Test
	void signOutWithoutCsrfTokenIsForbidden() throws Exception {
		var account = createAccount("ACTIVE", PASSWORD);
		var session = sessionOf(mockMvc.perform(login(account.email(), PASSWORD)).andReturn());

		mockMvc.perform(post("/api/auth/logout").session(session)).andExpect(status().isForbidden());

		mockMvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk());
	}

	// --- Storage -----------------------------------------------------------------------------

	@Test
	void passwordsAreStoredAsDelegatingEncoderHashes() {
		var account = createAccount("ACTIVE", PASSWORD);

		var hash = jdbcTemplate.queryForObject(
				"SELECT password_hash FROM identity.user_password_credentials WHERE user_id = ?", String.class,
				account.id());
		assertTrue(hash.startsWith("{bcrypt}"), hash);

		var other = createAccount("ACTIVE", null);
		var error = assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
				"INSERT INTO identity.user_password_credentials (user_id, password_hash) VALUES (?, 'plain-text')",
				other.id()));
		assertTrue(error.getMostSpecificCause().getMessage().contains("ck_user_password_credentials_hash"));
	}

	// --- Real HTTP flow: cookies as the browser sees them ------------------------------------

	@Test
	void browserFlowUsesHttpOnlySessionCookieAndRotatesTheCsrfToken() throws Exception {
		var account = createAccount("ACTIVE", PASSWORD);
		try (var client = HttpClient.newHttpClient()) {
			var csrf = client.send(request("/api/auth/csrf").GET().build(), HttpResponse.BodyHandlers.ofString());
			assertEquals(200, csrf.statusCode());
			var csrfCookie = cookie(csrf, "XSRF-TOKEN").orElseThrow();
			assertTrue(csrf.body().contains(cookieValue(csrfCookie)));
			assertTrue(cookie(csrf, "JSESSIONID").isEmpty(), "No session before sign-in");

			var login = client.send(request("/api/auth/login")
					.header("Content-Type", "application/json")
					.header("X-XSRF-TOKEN", cookieValue(csrfCookie))
					.header("Cookie", "XSRF-TOKEN=" + cookieValue(csrfCookie))
					.POST(HttpRequest.BodyPublishers.ofString(loginBody(account.email(), PASSWORD)))
					.build(), HttpResponse.BodyHandlers.ofString());
			assertEquals(200, login.statusCode(), login.body());
			var sessionCookie = cookie(login, "JSESSIONID").orElseThrow();
			assertTrue(sessionCookie.contains("HttpOnly"), sessionCookie);
			assertTrue(sessionCookie.contains("SameSite=Lax"), sessionCookie);
			assertTrue(sessionCookie.contains("Secure"), sessionCookie);
			var rotatedCsrf = login.headers().allValues("Set-Cookie").stream()
				.filter(value -> value.startsWith("XSRF-TOKEN=") && !value.startsWith("XSRF-TOKEN=;"))
				.reduce((first, second) -> second)
				.map(AuthenticationIntegrationTests::cookieValue)
				.orElseThrow();
			assertNotEquals(cookieValue(csrfCookie), rotatedCsrf);
			var cookies = "JSESSIONID=" + cookieValue(sessionCookie) + "; XSRF-TOKEN=" + rotatedCsrf;

			var me = client.send(request("/api/auth/me").header("Cookie", cookies).GET().build(),
					HttpResponse.BodyHandlers.ofString());
			assertEquals(200, me.statusCode());
			assertTrue(me.body().contains(account.id().toString()));

			var staleToken = client.send(request("/api/auth/logout")
					.header("Cookie", cookies)
					.header("X-XSRF-TOKEN", cookieValue(csrfCookie))
					.POST(HttpRequest.BodyPublishers.noBody())
					.build(), HttpResponse.BodyHandlers.ofString());
			assertEquals(403, staleToken.statusCode(), "The pre-login CSRF token must no longer work");

			var logout = client.send(request("/api/auth/logout")
					.header("Cookie", cookies)
					.header("X-XSRF-TOKEN", rotatedCsrf)
					.POST(HttpRequest.BodyPublishers.noBody())
					.build(), HttpResponse.BodyHandlers.ofString());
			assertEquals(204, logout.statusCode());

			var afterLogout = client.send(request("/api/auth/me").header("Cookie", cookies).GET().build(),
					HttpResponse.BodyHandlers.ofString());
			assertEquals(401, afterLogout.statusCode());
		}
	}

	// --- Helpers -----------------------------------------------------------------------------

	private record Account(UUID id, String email) {
	}

	private Account createAccount(String status, String password) {
		var email = "account-" + UUID.randomUUID() + "@example.com";
		var id = jdbcTemplate.queryForObject("""
				INSERT INTO identity.users (email_normalized, display_name, status)
				VALUES (?, 'Test account', ?) RETURNING id""", UUID.class, email, status);
		if (password != null) {
			jdbcTemplate.update("INSERT INTO identity.user_password_credentials (user_id, password_hash) VALUES (?, ?)",
					id, passwordEncoder.encode(password));
		}
		return new Account(id, email);
	}

	private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder login(String email,
			String password) {
		return post("/api/auth/login").with(csrf())
			.contentType(MediaType.APPLICATION_JSON)
			.content(loginBody(email, password));
	}

	private static String loginBody(String email, String password) {
		return "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password);
	}

	private static MockHttpSession sessionOf(MvcResult result) {
		var session = (MockHttpSession) result.getRequest().getSession(false);
		assertNotNull(session, "Expected a session after sign-in");
		return session;
	}

	private HttpRequest.Builder request(String path) {
		return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
	}

	private static Optional<String> cookie(HttpResponse<?> response, String name) {
		return response.headers().allValues("Set-Cookie").stream()
			.filter(value -> value.startsWith(name + "="))
			.findFirst();
	}

	private static String cookieValue(String setCookie) {
		var pair = setCookie.split(";", 2)[0];
		return pair.substring(pair.indexOf('=') + 1);
	}
}
