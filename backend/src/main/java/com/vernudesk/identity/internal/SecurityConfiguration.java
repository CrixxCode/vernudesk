package com.vernudesk.identity.internal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

import jakarta.servlet.DispatcherType;

import java.util.List;

/**
 * Server-side session with a cookie and CSRF protection (ADR-0005, VD-S1-05).
 *
 * <ul>
 * <li>Sign-in is a JSON endpoint ({@link AuthenticationController}); the session cookie is
 * {@code HttpOnly} and {@code SameSite=Lax} (see application.properties).</li>
 * <li>CSRF: the token travels in the {@code XSRF-TOKEN} cookie, readable by the Angular client,
 * which echoes it in the {@code X-XSRF-TOKEN} header on every state-changing request.</li>
 * <li>Deny by default: only health, the CSRF token, sign-in and the invitation preview and
 * acceptance are public, plus the API documentation when it is enabled (local profile only,
 * VD-035).</li>
 * </ul>
 */
@Configuration
class SecurityConfiguration {

	static final String LOGIN_PATH = "/api/auth/login";
	static final String LOGOUT_PATH = "/api/auth/logout";
	static final String CSRF_PATH = "/api/auth/csrf";

	/**
	 * Invitation preview and acceptance (VD-S1-08), served by the organizations module: the invited
	 * person may not have an account yet. The token in the body is the credential (ADR-0007).
	 */
	static final String[] INVITATION_PATHS = { "/api/invitations/preview", "/api/invitations/accept" };

	/** OpenAPI document and Swagger UI (VD-035), public only while springdoc is enabled. */
	static final String[] API_DOCUMENTATION_PATHS = { "/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html",
			"/swagger-ui/**" };

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, CsrfTokenRepository csrfTokenRepository,
			SecurityContextRepository securityContextRepository,
			@Value("${springdoc.api-docs.enabled:false}") boolean apiDocumentationEnabled) throws Exception {
		http
			.authorizeHttpRequests(requests -> {
				requests.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
					.requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
					.requestMatchers(HttpMethod.GET, CSRF_PATH).permitAll()
					.requestMatchers(HttpMethod.POST, LOGIN_PATH).permitAll()
					.requestMatchers(HttpMethod.POST, INVITATION_PATHS).permitAll();
				if (apiDocumentationEnabled) {
					requests.requestMatchers(HttpMethod.GET, API_DOCUMENTATION_PATHS).permitAll();
				}
				requests.requestMatchers("/api/**").authenticated()
					.anyRequest().denyAll();
			})
			.csrf(csrf -> csrf
				.csrfTokenRepository(csrfTokenRepository)
				// Plain (unmasked) tokens: the client copies the cookie value into the header.
				.csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
			.securityContext(context -> context.securityContextRepository(securityContextRepository))
			.logout(logout -> logout
				.logoutUrl(LOGOUT_PATH)
				.logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
			.exceptionHandling(exceptions -> exceptions
				.authenticationEntryPoint(ProblemResponses.unauthorized())
				.accessDeniedHandler(ProblemResponses.forbidden()))
			.formLogin(form -> form.disable())
			.httpBasic(basic -> basic.disable())
			.requestCache(cache -> cache.disable());
		return http.build();
	}

	@Bean
	CsrfTokenRepository csrfTokenRepository() {
		return CookieCsrfTokenRepository.withHttpOnlyFalse();
	}

	@Bean
	SecurityContextRepository securityContextRepository() {
		return new HttpSessionSecurityContextRepository();
	}

	/** New session id (session fixation) and new CSRF token after every successful sign-in. */
	@Bean
	SessionAuthenticationStrategy sessionAuthenticationStrategy(CsrfTokenRepository csrfTokenRepository) {
		return new CompositeSessionAuthenticationStrategy(List.of(new ChangeSessionIdAuthenticationStrategy(),
				new CsrfAuthenticationStrategy(csrfTokenRepository)));
	}

	/** Bcrypt today; the "{id}" prefix in each hash lets the algorithm change later (ADR-0005). */
	@Bean
	PasswordEncoder passwordEncoder() {
		return PasswordEncoderFactories.createDelegatingPasswordEncoder();
	}

	@Bean
	AuthenticationManager authenticationManager(AccountUserDetailsService accounts, PasswordEncoder passwordEncoder) {
		var provider = new DaoAuthenticationProvider(accounts);
		provider.setPasswordEncoder(passwordEncoder);
		return new ProviderManager(provider);
	}
}
