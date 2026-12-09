package com.vernudesk;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

/**
 * General information of the OpenAPI document served by springdoc (VD-035). The document and
 * Swagger UI are only enabled by the local profile; each module documents its own endpoints.
 */
@Configuration(proxyBeanMethods = false)
class ApiDocumentationConfiguration {

	@Bean
	OpenAPI vernuDeskOpenApi() {
		return new OpenAPI().info(new Info()
			.title("VernuDesk API")
			.version("v0")
			.description("""
					Session cookie with CSRF protection (ADR-0005). To try the API from Swagger UI: \
					call `GET /api/auth/csrf` first, then `POST /api/auth/login`. Swagger UI copies the \
					`XSRF-TOKEN` cookie into the `X-XSRF-TOKEN` header and the browser keeps the session \
					cookie."""));
	}
}
