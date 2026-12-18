package com.vernudesk.organizations.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vernudesk.identity.AccountDirectory;
import com.vernudesk.identity.EmailAddresses;
import com.vernudesk.organizations.PlatformPermission;
import com.vernudesk.organizations.internal.OrganizationInvitations.IssuedInvitation;

/**
 * Onboarding of organizations by the platform operator (VD-S1-04, VD-023, VD-038): create an
 * organization and invite its first owner or administrator, who then invites everyone else.
 *
 * <p>The operator is not a member, so these are the second place where the organization context
 * is bound without a membership (ADR-0008). It is bound only after {@link PlatformAccess} checks
 * the platform permission, only to write the new organization and its first invitation, and the
 * responses never carry the organization's members or other private data.
 */
@Service
class PlatformOrganizations {

	private static final EnumSet<MembershipRole> FIRST_ADMIN_ROLES = EnumSet.of(MembershipRole.OWNER,
			MembershipRole.ADMIN);

	private final PlatformAccess access;
	private final OrganizationDatabaseContext organizationContext;
	private final OrganizationRepository organizations;
	private final OrganizationMembershipRepository memberships;
	private final OrganizationInvitationRepository invitations;
	private final AccountDirectory accounts;
	private final InvitationTokens tokens;
	private final Duration timeToLive;
	private final String acceptUrl;

	PlatformOrganizations(PlatformAccess access, OrganizationDatabaseContext organizationContext,
			OrganizationRepository organizations, OrganizationMembershipRepository memberships,
			OrganizationInvitationRepository invitations, AccountDirectory accounts, InvitationTokens tokens,
			@Value("${vernudesk.invitations.time-to-live}") Duration timeToLive,
			@Value("${vernudesk.invitations.accept-url}") String acceptUrl) {
		this.access = access;
		this.organizationContext = organizationContext;
		this.organizations = organizations;
		this.memberships = memberships;
		this.invitations = invitations;
		this.accounts = accounts;
		this.tokens = tokens;
		this.timeToLive = timeToLive;
		this.acceptUrl = acceptUrl;
	}

	/** Creates the organization already {@code ACTIVE} (ADR-0006, answer 6). Needs {@code tenants:create}. */
	@Transactional
	public CreatedOrganization create(String slug, String name) {
		access.require(PlatformPermission.TENANTS_CREATE);
		var organization = organizations.save(new Organization(slug, name.strip(), OrganizationStatus.ACTIVE));
		// The id exists after persist; the tenant policy accepts the insert only for this context.
		organizationContext.bind(organization.getId());
		try {
			organizations.flush();
		}
		catch (DataIntegrityViolationException exception) {
			if (violates(exception, "uq_organizations_slug")) {
				throw PlatformProblems.slugTaken();
			}
			throw exception;
		}
		return new CreatedOrganization(organization.getId(), organization.getSlug(), organization.getName(),
				organization.getStatus());
	}

	/**
	 * Invites the first {@code OWNER} or {@code ADMIN} of an active organization that has neither
	 * yet. Needs {@code tenants:invite_first_admin}. A new first invitation replaces the pending
	 * ones the operator issued before (for instance after a typo in the address): they are revoked.
	 */
	@Transactional
	public IssuedInvitation inviteFirstAdmin(UUID organizationId, String email, MembershipRole role) {
		access.require(PlatformPermission.TENANTS_INVITE_FIRST_ADMIN);
		if (!FIRST_ADMIN_ROLES.contains(role)) {
			throw PlatformProblems.notAFirstAdminRole();
		}
		organizationContext.bind(organizationId);
		organizations.findById(organizationId)
			.filter(organization -> organization.getStatus() == OrganizationStatus.ACTIVE)
			.orElseThrow(PlatformProblems::organizationNotFound);
		if (memberships.existsByOrganizationIdAndStatusAndRoleIn(organizationId, MembershipStatus.ACTIVE,
				FIRST_ADMIN_ROLES)) {
			throw PlatformProblems.firstAdminExists();
		}

		var normalized = EmailAddresses.normalize(email);
		var alreadyMember = accounts.findIdByEmail(normalized)
			.flatMap(userId -> memberships.findByOrganizationIdAndUserId(organizationId, userId))
			.filter(membership -> membership.getStatus() == MembershipStatus.ACTIVE)
			.isPresent();
		if (alreadyMember) {
			throw InvitationProblems.alreadyMember();
		}

		var now = Instant.now();
		invitations.findByOrganizationIdAndStatusAndInvitedByMembershipIdIsNull(organizationId,
				InvitationStatus.PENDING)
			.forEach(OrganizationInvitation::revoke);
		invitations.flush();
		// What is left pending for this address was issued by a former member.
		var pending = invitations.findByOrganizationIdAndEmailNormalizedAndStatus(organizationId, normalized,
				InvitationStatus.PENDING);
		if (pending.isPresent()) {
			if (pending.get().isUsableAt(now)) {
				throw InvitationProblems.pendingInvitationExists();
			}
			pending.get().expire();
			invitations.flush();
		}

		var token = tokens.issue();
		var invitation = invitations.saveAndFlush(new OrganizationInvitation(organizationId, normalized, role, null,
				token.hash(), now.plus(timeToLive)));
		return OrganizationInvitations.issuedOf(invitation, token.value(), acceptUrl, now);
	}

	private static boolean violates(DataIntegrityViolationException exception, String constraint) {
		var cause = NestedExceptionUtils.getMostSpecificCause(exception).getMessage();
		return cause != null && cause.contains(constraint);
	}

	/** The new organization's metadata: the only data about it the operator gets back. */
	record CreatedOrganization(UUID id, String slug, String name, OrganizationStatus status) {
	}
}
