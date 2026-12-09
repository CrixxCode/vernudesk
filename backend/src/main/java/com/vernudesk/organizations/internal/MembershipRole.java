package com.vernudesk.organizations.internal;

/**
 * Predefined organization roles (VD-021). Provisional code column until the RBAC catalog of
 * VD-S1-03 exists (ADR-0004); values match {@code ck_organization_memberships_role}.
 */
enum MembershipRole {
	OWNER, ADMIN, AGENT, CUSTOMER
}
