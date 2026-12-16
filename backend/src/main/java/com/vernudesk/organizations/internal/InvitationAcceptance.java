package com.vernudesk.organizations.internal;

import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vernudesk.identity.AccountDirectory;
import com.vernudesk.identity.AccountRegistration;
import com.vernudesk.identity.CurrentAccount;

/**
 * Preview and acceptance of an invitation by the invited person (VD-S1-08, VD-037, ADR-0007).
 *
 * <p><strong>Exception to the RLS rule of AGENTS.md (ADR-0007):</strong> the invited person is
 * not a member yet, so the organization context is bound <em>before</em> any membership exists.
 * The token takes the place of the membership as the credential: the context is bound only to
 * look up the invitation by organization <em>and</em> token hash, and every failure answers the
 * same {@code 404} and rolls the transaction back. Nothing else is read before the token matches
 * a usable invitation.
 *
 * <p>Accepting: if an account already uses the invited address, the request must come from that
 * account's session; otherwise a new account is created with the name and password given
 * (provisional: nobody checks that the person controls the address until the link is sent by
 * email, VD-037). A disabled membership is reactivated with the invited role. The invitation can
 * be accepted only once: its row is locked and its state becomes {@code ACCEPTED}.
 */
@Service
class InvitationAcceptance {

	private final InvitationTokens tokens;
	private final OrganizationDatabaseContext organizationContext;
	private final OrganizationInvitationRepository invitations;
	private final OrganizationRepository organizations;
	private final OrganizationMembershipRepository memberships;
	private final AccountDirectory accounts;
	private final AccountRegistration registration;
	private final CurrentAccount currentAccount;

	InvitationAcceptance(InvitationTokens tokens, OrganizationDatabaseContext organizationContext,
			OrganizationInvitationRepository invitations, OrganizationRepository organizations,
			OrganizationMembershipRepository memberships, AccountDirectory accounts, AccountRegistration registration,
			CurrentAccount currentAccount) {
		this.tokens = tokens;
		this.organizationContext = organizationContext;
		this.invitations = invitations;
		this.organizations = organizations;
		this.memberships = memberships;
		this.accounts = accounts;
		this.registration = registration;
		this.currentAccount = currentAccount;
	}

	/** What the invited person needs before accepting; reveals nothing without a valid token. */
	@Transactional
	public InvitationPreview preview(UUID organizationId, String token) {
		var usable = findUsable(organizationId, token);
		return new InvitationPreview(usable.organization().getName(), usable.invitation().getEmailNormalized(),
				usable.invitation().getRole(), usable.invitation().getExpiresAt(),
				accounts.findIdByEmail(usable.invitation().getEmailNormalized()).isPresent());
	}

	@Transactional
	public AcceptedInvitation accept(UUID organizationId, String token, String displayName, String password) {
		var invitation = findUsable(organizationId, token).invitation();
		var sessionAccount = currentAccount.userId();
		var existingAccount = accounts.findIdByEmail(invitation.getEmailNormalized());

		UUID userId;
		if (existingAccount.isPresent()) {
			if (sessionAccount.isEmpty()) {
				throw InvitationProblems.signInRequired();
			}
			if (!sessionAccount.get().equals(existingAccount.get())) {
				throw InvitationProblems.invitedToAnotherAccount();
			}
			userId = existingAccount.get();
		}
		else {
			if (sessionAccount.isPresent()) {
				// Signed in as someone else: the address of the invitation is not theirs.
				throw InvitationProblems.invitedToAnotherAccount();
			}
			userId = registration.register(invitation.getEmailNormalized(), displayName, password);
		}

		var existingMembership = memberships.findByOrganizationIdAndUserId(organizationId, userId);
		if (existingMembership.isPresent()) {
			var membership = existingMembership.get();
			if (membership.getStatus() == MembershipStatus.ACTIVE) {
				throw InvitationProblems.alreadyMember();
			}
			membership.reactivate(invitation.getRole());
		}
		else {
			memberships.save(new OrganizationMembership(organizationId, userId, invitation.getRole()));
		}
		invitation.accept(Instant.now());
		return new AcceptedInvitation(organizationId, userId, invitation.getRole());
	}

	/**
	 * The one place where the organization context is bound without a membership (ADR-0007). Must
	 * run in the caller's transaction, which a failure rolls back.
	 */
	private UsableInvitation findUsable(UUID organizationId, String token) {
		var tokenHash = tokens.hashOf(token).orElseThrow(InvitationProblems::invalidInvitation);
		organizationContext.bind(organizationId);
		var invitation = invitations.findForUpdateByOrganizationIdAndTokenHash(organizationId, tokenHash)
			.filter(candidate -> candidate.isUsableAt(Instant.now()))
			.orElseThrow(InvitationProblems::invalidInvitation);
		var organization = organizations.findById(organizationId)
			.filter(candidate -> candidate.getStatus() == OrganizationStatus.ACTIVE)
			.orElseThrow(InvitationProblems::invalidInvitation);
		return new UsableInvitation(invitation, organization);
	}

	private record UsableInvitation(OrganizationInvitation invitation, Organization organization) {
	}

	/**
	 * @param accountExists whether the invited address already has an account: the client then
	 *        asks the person to sign in instead of choosing a name and password
	 */
	record InvitationPreview(String organizationName, String email, MembershipRole role, Instant expiresAt,
			boolean accountExists) {
	}

	record AcceptedInvitation(UUID organizationId, UUID userId, MembershipRole role) {
	}
}
