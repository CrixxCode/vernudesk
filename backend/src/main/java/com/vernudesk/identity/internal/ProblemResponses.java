package com.vernudesk.identity.internal;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

import jakarta.servlet.http.HttpServletResponse;

/**
 * RFC 9457 problem responses for requests rejected by the security filter chain, consistent
 * with the problem details produced by Spring MVC and without internal details.
 */
final class ProblemResponses {

	private ProblemResponses() {
	}

	static AuthenticationEntryPoint unauthorized() {
		return (request, response, exception) -> write(response, HttpStatus.UNAUTHORIZED,
				"Authentication is required.");
	}

	static AccessDeniedHandler forbidden() {
		return (request, response, exception) -> write(response, HttpStatus.FORBIDDEN,
				"The request was rejected.");
	}

	static void write(HttpServletResponse response, HttpStatus status, String detail) throws IOException {
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.getWriter().write("""
				{"type":"about:blank","title":"%s","status":%d,"detail":"%s"}"""
				.formatted(status.getReasonPhrase(), status.value(), detail));
	}
}
