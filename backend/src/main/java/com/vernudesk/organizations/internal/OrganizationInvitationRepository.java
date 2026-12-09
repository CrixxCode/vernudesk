package com.vernudesk.organizations.internal;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Subject to row-level security: callers bind the organization context first. */
interface OrganizationInvitationRepository extends JpaRepository<OrganizationInvitation, UUID> {
}
