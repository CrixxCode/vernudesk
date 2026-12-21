package com.vernudesk;

import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApplicationModulesTests {

	@Test
	void moduleBoundariesAreValid() {
		var modules = ApplicationModules.of(VernuDeskApplication.class);
		var names = modules.stream()
				.map(module -> module.getIdentifier().toString())
				.collect(Collectors.toSet());
		assertEquals(Set.of("identity", "organizations", "tickets", "knowledge", "assistant", "communications",
				"storage"), names);
		modules.verify();
	}
}
