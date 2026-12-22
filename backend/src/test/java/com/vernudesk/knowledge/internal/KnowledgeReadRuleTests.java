package com.vernudesk.knowledge.internal;

import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.vernudesk.organizations.OrganizationMember;
import com.vernudesk.organizations.OrganizationPermission;

import static com.vernudesk.organizations.OrganizationPermission.KNOWLEDGE_MANAGE;
import static com.vernudesk.organizations.OrganizationPermission.KNOWLEDGE_READ_INTERNAL;
import static com.vernudesk.organizations.OrganizationPermission.KNOWLEDGE_READ_SHARED;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Who reads which document (VD-S3-03): the four roles of the permission matrix v1 (ADR-0006)
 * against the four combinations of visibility and publication.
 */
class KnowledgeReadRuleTests {

	private static final UUID ORGANIZATION = UUID.fromString("01a25d08-b68e-7c42-b1c9-7b919407a02e");

	@Test
	void eachRoleReadsWhatTheMatrixAllows() {
		var owner = member("OWNER", KNOWLEDGE_MANAGE, KNOWLEDGE_READ_INTERNAL, KNOWLEDGE_READ_SHARED);
		var admin = member("ADMIN", KNOWLEDGE_MANAGE, KNOWLEDGE_READ_INTERNAL, KNOWLEDGE_READ_SHARED);
		var agent = member("AGENT", KNOWLEDGE_READ_INTERNAL, KNOWLEDGE_READ_SHARED);
		var customer = member("CUSTOMER", KNOWLEDGE_READ_SHARED);
		var nobody = member("CUSTOMER");

		// internal draft, shared draft, internal published, shared published
		expect(owner, true, true, true, true);
		expect(admin, true, true, true, true);
		expect(agent, false, false, true, true);
		expect(customer, false, false, false, true);
		expect(nobody, false, false, false, false);
	}

	private static void expect(OrganizationMember member, boolean internalDraft, boolean sharedDraft,
			boolean internalPublished, boolean sharedPublished) {
		assertEquals(internalDraft, KnowledgeDocuments.canRead(member, document(DocumentVisibility.INTERNAL, false)),
				member.role() + " / internal draft");
		assertEquals(sharedDraft,
				KnowledgeDocuments.canRead(member, document(DocumentVisibility.SHARED_WITH_CUSTOMERS, false)),
				member.role() + " / shared draft");
		assertEquals(internalPublished, KnowledgeDocuments.canRead(member, document(DocumentVisibility.INTERNAL, true)),
				member.role() + " / internal published");
		assertEquals(sharedPublished,
				KnowledgeDocuments.canRead(member, document(DocumentVisibility.SHARED_WITH_CUSTOMERS, true)),
				member.role() + " / shared published");
	}

	private static KnowledgeDocument document(DocumentVisibility visibility, boolean published) {
		var document = KnowledgeDocument.article(ORGANIZATION, UUID.randomUUID(), "Title", "Text", visibility);
		if (published) {
			document.publish();
		}
		return document;
	}

	private static OrganizationMember member(String role, OrganizationPermission... permissions) {
		return new OrganizationMember(UUID.randomUUID(), UUID.randomUUID(), ORGANIZATION, role, Set.of(permissions));
	}
}
