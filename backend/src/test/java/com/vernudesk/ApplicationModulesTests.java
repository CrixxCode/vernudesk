package com.vernudesk;

import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RestController;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.vernudesk.organizations.BackgroundOrganizationContext;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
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

	/**
	 * The background organization context binds an organization without a membership check
	 * (ADR-0010), so no request handler may reach it: an organization id from a request must
	 * always go through OrganizationAccess.
	 */
	@Test
	void noControllerUsesTheBackgroundOrganizationContext() {
		var classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
			.importPackages("com.vernudesk");
		noClasses().that()
			.areAnnotatedWith(RestController.class)
			.or()
			.areAnnotatedWith(Controller.class)
			.should()
			.dependOnClassesThat()
			.areAssignableTo(BackgroundOrganizationContext.class)
			.check(classes);
	}

	/**
	 * Vectors are organization data that may reveal the text they come from (ADR-0011): no
	 * controller reads them, searches them or calls the embedding provider. Only the background
	 * indexer writes them, and only {@code ChunkSearch} queries them, for the assistant of Sprint 4
	 * (VD-048).
	 */
	@Test
	void noControllerTouchesTheVectorsOrTheEmbeddingProvider() {
		var classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
			.importPackages("com.vernudesk");
		noClasses().that()
			.areAnnotatedWith(RestController.class)
			.or()
			.areAnnotatedWith(Controller.class)
			.should()
			.dependOnClassesThat()
			.haveFullyQualifiedName("com.vernudesk.knowledge.internal.ChunkEmbeddingStore")
			.orShould()
			.dependOnClassesThat()
			.haveFullyQualifiedName("com.vernudesk.knowledge.internal.ChunkEmbedder")
			.orShould()
			.dependOnClassesThat()
			.haveFullyQualifiedName("com.vernudesk.knowledge.internal.ChunkSearch")
			.orShould()
			.dependOnClassesThat()
			.resideInAPackage("org.springframework.ai..")
			.check(classes);
	}
}
