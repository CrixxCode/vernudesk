package com.vernudesk.organizations;

/**
 * Permissions of scope {@code ORGANIZATION}, matrix v1 (VD-036, ADR-0006). Each one is valid only
 * in the organization of the membership that grants it; permissions are never combined across
 * organizations.
 *
 * <p>The codes match the catalog seeded by {@code V5__rbac_catalog.sql}; a test compares both.
 * A permission says which action may be attempted: the owning module still checks the resource
 * (for example, that a customer is the requester of the ticket).
 */
public enum OrganizationPermission {

	ORGANIZATION_READ("organization:read"),
	MEMBERS_READ("members:read"),
	MEMBERS_MANAGE("members:manage"),
	MEMBERS_MANAGE_ADMINS("members:manage_admins"),
	INVITATIONS_READ("invitations:read"),
	INVITATIONS_MANAGE("invitations:manage"),
	TICKETS_CREATE("tickets:create"),
	TICKETS_READ_OWN("tickets:read_own"),
	TICKETS_READ_ALL("tickets:read_all"),
	TICKETS_UPDATE("tickets:update"),
	TICKETS_ASSIGN("tickets:assign"),
	TICKET_COMMENTS_CREATE_PUBLIC("ticket_comments:create_public"),
	TICKET_COMMENTS_INTERNAL("ticket_comments:internal"),
	TICKET_ATTACHMENTS_UPLOAD("ticket_attachments:upload"),
	TICKET_ATTACHMENTS_DOWNLOAD("ticket_attachments:download"),
	KNOWLEDGE_READ_SHARED("knowledge:read_shared"),
	KNOWLEDGE_READ_INTERNAL("knowledge:read_internal"),
	KNOWLEDGE_MANAGE("knowledge:manage"),
	ASSISTANT_USE("assistant:use"),
	DASHBOARD_READ("dashboard:read"),
	AUDIT_READ("audit:read");

	private final String code;

	OrganizationPermission(String code) {
		this.code = code;
	}

	/** The {@code resource:action} code stored in the catalog. */
	public String code() {
		return code;
	}
}
