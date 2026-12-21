package com.vernudesk.organizations.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Subject to row-level security: callers bind the organization (or user) context first. */
interface OrganizationMembershipRepository extends JpaRepository<OrganizationMembership, UUID> {

	List<OrganizationMembership> findByUserId(UUID userId);

	List<OrganizationMembership> findByUserIdAndStatus(UUID userId, MembershipStatus status);

	List<OrganizationMembership> findByOrganizationIdAndStatus(UUID organizationId, MembershipStatus status);

	Optional<OrganizationMembership> findByOrganizationIdAndUserId(UUID organizationId, UUID userId);

	Optional<OrganizationMembership> findByOrganizationIdAndId(UUID organizationId, UUID id);

	List<OrganizationMembership> findByOrganizationIdAndIdIn(UUID organizationId, Collection<UUID> ids);

	boolean existsByOrganizationIdAndStatusAndRoleIn(UUID organizationId, MembershipStatus status,
			Collection<MembershipRole> roles);
}
