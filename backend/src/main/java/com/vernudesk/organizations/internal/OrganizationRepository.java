package com.vernudesk.organizations.internal;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Subject to row-level security: callers bind the organization (or user) context first. */
interface OrganizationRepository extends JpaRepository<Organization, UUID> {

	List<Organization> findByIdInAndStatus(Collection<UUID> ids, OrganizationStatus status);
}
