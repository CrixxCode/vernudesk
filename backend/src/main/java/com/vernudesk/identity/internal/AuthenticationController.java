package com.vernudesk.identity.internal;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vernudesk.identity.AccountRegistration;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Email and password sign-in with a server-side session (ADR-0005). Sign-out is handled by the
 * security filter chain at {@code POST /api/auth/logout}.
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = AuthenticationApiDocumentation.TAG)
class AuthenticationController {

	/** Same limit as account creation, so that every stored password can be used to sign in. */
	private static final int MAX_PASSWORD_BYTES = AccountRegistration.MAX_PASSWORD_BYTES;

	private final AuthenticationManager authenticationManager;
	private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
	private final SecurityContextRepository securityContextRepository;

	AuthenticationController(AuthenticationManager authenticationManager,
			SessionAuthenticationStrategy sessionAuthenticationStrategy,
			SecurityContextRepository securityContextRepository) {
		this.authenticationManager = authenticationManager;
		this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
		this.securityContextRepository = securityContextRepository;
	}

	/** Issues the CSRF token (also set in the {@code XSRF-TOKEN} cookie) before sign-in. */
	@GetMapping("/csrf")
	@Operation(summary = "Get the CSRF token", description = "Also sets the `XSRF-TOKEN` cookie.")
	Map<String, String> csrf(@Parameter(hidden = true) CsrfToken token) {
		return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
	}

	@PostMapping("/login")
	@Operation(summary = "Sign in with email and password",
			description = "Requires the `X-XSRF-TOKEN` header. Starts a session and rotates the CSRF token.")
	@ApiResponse(responseCode = "200", description = "Signed in.",
			content = @Content(schema = @Schema(implementation = CurrentAccountResponse.class)))
	@ApiResponse(responseCode = "401", description = "Invalid email or password.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403", description = "Missing or invalid CSRF token.",
			content = @Content(mediaType = "application/problem+json"))
	ResponseEntity<?> login(@Valid @RequestBody LoginRequest login, HttpServletRequest request,
			HttpServletResponse response) {
		if (login.password().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
			return invalidCredentials();
		}
		try {
			var authentication = authenticationManager
				.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(login.email(), login.password()));
			sessionAuthenticationStrategy.onAuthentication(authentication, request, response);
			var context = SecurityContextHolder.getContextHolderStrategy().createEmptyContext();
			context.setAuthentication(authentication);
			SecurityContextHolder.getContextHolderStrategy().setContext(context);
			securityContextRepository.saveContext(context, request, response);
			// Load the CSRF token rotated by the session strategy so its cookie is sent now.
			if (request.getAttribute(CsrfToken.class.getName()) instanceof CsrfToken csrfToken) {
				csrfToken.getToken();
			}
			return ResponseEntity.ok(CurrentAccountResponse.of((AccountPrincipal) authentication.getPrincipal()));
		}
		catch (AuthenticationException exception) {
			return invalidCredentials();
		}
	}

	@GetMapping("/me")
	@Operation(summary = "Get the signed-in account")
	@ApiResponse(responseCode = "200", description = "The signed-in account.")
	@ApiResponse(responseCode = "401", description = "No session.",
			content = @Content(mediaType = "application/problem+json"))
	CurrentAccountResponse me(@AuthenticationPrincipal AccountPrincipal principal) {
		return CurrentAccountResponse.of(principal);
	}

	/** Same answer for unknown emails, wrong passwords and disabled accounts. */
	private static ResponseEntity<ProblemDetail> invalidCredentials() {
		return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
			.body(ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Invalid email or password."));
	}

	record LoginRequest(@NotBlank @Size(max = 320) String email, @NotBlank @Size(max = 1024) String password) {

		@Override
		public String toString() {
			return "LoginRequest[email=" + email + ", password=****]";
		}
	}

	record CurrentAccountResponse(String id, String email, String displayName) {

		static CurrentAccountResponse of(AccountPrincipal principal) {
			return new CurrentAccountResponse(principal.userId().toString(), principal.email(),
					principal.displayName());
		}
	}
}
