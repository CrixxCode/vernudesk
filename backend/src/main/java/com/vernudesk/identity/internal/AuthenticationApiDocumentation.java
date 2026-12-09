package com.vernudesk.identity.internal;

import java.util.List;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;

/**
 * Documents sign-out in the OpenAPI document (VD-035). It is handled by the security filter chain,
 * not by a controller, so springdoc cannot discover it.
 */
@Configuration(proxyBeanMethods = false)
class AuthenticationApiDocumentation {

	static final String TAG = "Authentication";

	@Bean
	OpenApiCustomizer signOutOperation() {
		return openApi -> openApi.path(SecurityConfiguration.LOGOUT_PATH, new PathItem().post(new Operation()
			.tags(List.of(TAG))
			.operationId("logout")
			.summary("Sign out")
			.description("Invalidates the session. Requires the `X-XSRF-TOKEN` header.")
			.responses(new ApiResponses()
				.addApiResponse("204", new ApiResponse().description("Signed out."))
				.addApiResponse("403", new ApiResponse().description("Missing or invalid CSRF token.")))));
	}
}
