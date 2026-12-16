package com.vernudesk.organizations;

/**
 * Permissions of scope {@code PLATFORM}, matrix v1 (VD-023, VD-036, ADR-0006). They let the platform
 * operator manage organizations as tenants and never grant access to an organization's private
 * data: the catalog cannot give a platform role any {@link OrganizationPermission}.
 *
 * <p>The codes match the catalog seeded by {@code V5__rbac_catalog.sql}; a test compares both.
 */
public enum PlatformPermission {

	TENANTS_CREATE("tenants:create"),
	TENANTS_READ("tenants:read"),
	TENANTS_INVITE_FIRST_ADMIN("tenants:invite_first_admin");

	private final String code;

	PlatformPermission(String code) {
		this.code = code;
	}

	/** The {@code resource:action} code stored in the catalog. */
	public String code() {
		return code;
	}
}
