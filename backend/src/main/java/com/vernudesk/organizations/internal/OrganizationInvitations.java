package com.vernudesk.organizations.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vernudesk.identity.AccountDirectory;
import com.vernudesk.identity.EmailAddresses;
import com.vernudesk.organizations.OrganizationAccess;
import com.vernudesk.organizations.OrganizationAccessDeniedException;
import com.vernudesk.organizations.OrganizationMember;
import com.vernudesk.organizations.OrganizationPermission;

/**
 * Invitations managed by the members of an organization (VD-S1-08, VD-037): issue, list and
 * revoke. Every method checks access with {@link OrganizationAccess} first.
 *
 * <p>Domain rules (ADR-0006 section 4): {@code invitations:manage} invites {@code AGENT} and
 * {@code CUSTOMER}; inviting or revoking an {@code ADMIN} also needs {@code members:manage_admins}
 * (only the {@code OWNER}); the {@code OWNER} role is never granted by these invitations.
 *
 * <p>Provisional delivery (VD-037): until outgoing email exists (Sprint 5, P-3), the token is
 * returned once, in the response that creates the invitation, and the inviter shares the link.
 */
@Service
class OrganizationInvitations {

	private final OrganizationAccess access;
	private final OrganizationInvitationRepository invitations;
	private final OrganizationMembershipRepository memberships;
	private final AccountDirectory accounts;
	private final InvitationTokens tokens;
	private final Duration timeToLive;
	private final String acceptUrl;

	OrganizationInvitations(OrganizationAccess access, OrganizationInvitationRepository invitations,
			OrganizationMembershipRepository memberships, AccountDirectory accounts, InvitationTokens tokens,
			@Value("${vernudesk.invitations.time-to-live}") Duration timeToLive,
			@Value("${vernudesk.invitations.accept-url}") String acceptUrl) {
		this.access = access;
		this.invitations = invitations;
		this.memberships = memberships;
		this.accounts = accounts;
		this.tokens = tokens;
		this.timeToLive = timeToLive;
		this.acceptUrl = acceptUrl;
	}

	@Transactional
	public IssuedInvitation issue(UUID organizationId, String email, MembershipRole role) {
		var member = access.require(organizationId, OrganizationPermission.INVITATIONS_MANAGE);
		requireCanHandleRole(member, role);
		var normalized = EmailAddresses.normalize(email);

		var alreadyMember = accounts.findIdByEmail(normalized)
			.flatMap(userId -> memberships.findByOrganizationIdAndUserId(organizationId, userId))
			.filter(membership -> membership.getStatus() == MembershipStatus.ACTIVE)
			.isPresent();
		if (alreadyMember) {
			throw InvitationProblems.alreadyMember();
		}

		var now = Instant.now();
		var pending = invitations.findByOrganizationIdAndEmailNormalizedAndStatus(organizationId, normalized,
				InvitationStatus.PENDING);
		if (pending.isPresent()) {
			if (pending.get().isUsableAt(now)) {
				throw InvitationProblems.pendingInvitationExists();
			}
			// Expired but still PENDING: mark it now, before the insert, because the partial unique
			// index allows only one pending invitation per address (ADR-0004).
			pending.get().expire();
			invitations.flush();
		}

		var token = tokens.issue();
		var invitation = invitations.saveAndFlush(new OrganizationInvitation(organizationId, normalized, role,
				member.membershipId(), token.hash(), now.plus(timeToLive)));
		return issuedOf(invitation, token.value(), acceptUrl, now);
	}

	/** Pending invitations, newest first; never their tokens ({@code invitations:read}). */
	@Transactional(readOnly = true)
	public List<InvitationSummary> listPending(UUID organizationId) {
		access.require(organizationId, OrganizationPermission.INVITATIONS_READ);
		var now = Instant.now();
		return invitations
			.findByOrganizationIdAndStatusOrderByCreatedAtDesc(organizationId, InvitationStatus.PENDING)
			.stream()
			.map(invitation -> summaryOf(invitation, now))
			.toList();
	}

	@Transactional
	public void revoke(UUID organizationId, UUID invitationId) {
		var member = access.require(organizationId, OrganizationPermission.INVITATIONS_MANAGE);
		var invitation = invitations.findForUpdateByOrganizationIdAndId(organizationId, invitationId)
			.orElseThrow(InvitationProblems::invitationNotFound);
		requireCanHandleRole(member, invitation.getRole());
		if (!invitation.isPending()) {
			throw InvitationProblems.invitationNotPending();
		}
		invitation.revoke();
	}

	private static void requireCanHandleRole(OrganizationMember member, MembershipRole role) {
		if (role == MembershipRole.OWNER) {
			throw InvitationProblems.roleCannotBeInvited();
		}
		if (role == MembershipRole.ADMIN && !member.has(OrganizationPermission.MEMBERS_MANAGE_ADMINS)) {
			throw new OrganizationAccessDeniedException();
		}
	}

	/** The response that shows the token: built once, when the invitation is created. */
	static IssuedInvitation issuedOf(OrganizationInvitation invitation, String token, String acceptUrl, Instant now) {
		return new IssuedInvitation(summaryOf(invitation, now), token,
				acceptUrl + "#organization=" + invitation.getOrganizationId() + "&token=" + token);
	}

	static InvitationSummary summaryOf(OrganizationInvitation invitation, Instant now) {
		var status = invitation.isPending() && !invitation.isUsableAt(now) ? InvitationStatus.EXPIRED
				: invitation.getStatus();
		return new InvitationSummary(invitation.getId(), invitation.getEmailNormalized(), invitation.getRole(), status,
				invitation.getExpiresAt(), invitation.getCreatedAt());
	}

	/** An invitation without its token. {@code EXPIRED} is shown as soon as it has expired. */
	record InvitationSummary(UUID id, String email, MembershipRole role, InvitationStatus status, Instant expiresAt,
			Instant createdAt) {
	}

	/** Returned once, when the invitation is created: the only time the token is visible. */
	record IssuedInvitation(InvitationSummary invitation, String token, String acceptUrl) {
	}
}
