package com.vernudesk;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** OpenAPI document and Swagger UI when enabled, as the local profile does (VD-035). */
@SpringBootTest(properties = { "springdoc.api-docs.enabled=true", "springdoc.swagger-ui.enabled=true" })
@AutoConfigureMockMvc
class ApiDocumentationIntegrationTests {

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		TestDatabase.registerProperties(registry);
	}

	@Autowired
	private MockMvc mockMvc;

	@Test
	void apiDocumentIsPublicAndDescribesTheEndpoints() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.info.title").value("VernuDesk API"))
			.andExpect(jsonPath("$.paths['/api/auth/csrf'].get").exists())
			.andExpect(jsonPath("$.paths['/api/auth/csrf'].get.parameters").doesNotExist())
			.andExpect(jsonPath("$.paths['/api/auth/login'].post.requestBody").exists())
			.andExpect(jsonPath("$.paths['/api/auth/login'].post.responses['200']").exists())
			.andExpect(jsonPath("$.paths['/api/auth/me'].get.parameters").doesNotExist())
			.andExpect(jsonPath("$.paths['/api/auth/logout'].post.responses['204']").exists())
			.andExpect(jsonPath("$.paths['/api/organizations'].get.parameters").doesNotExist())
			.andExpect(jsonPath("$.paths['/api/organizations/{organizationId}/tickets'].post.requestBody").exists())
			.andExpect(jsonPath("$.paths['/api/organizations/{organizationId}/tickets'].get.responses['200']").exists())
			.andExpect(jsonPath("$.paths['/api/organizations/{organizationId}/tickets/{ticketId}'].get.responses['404']")
				.exists());
	}

	@Test
	void swaggerUiIsPublicAndSendsTheCsrfHeader() throws Exception {
		mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
		mockMvc.perform(get("/swagger-ui/swagger-initializer.js"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("X-XSRF-TOKEN")));
	}

	@Test
	void documentationDoesNotOpenTheApi() throws Exception {
		mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
		mockMvc.perform(post("/v3/api-docs")).andExpect(status().isForbidden());
	}
}
