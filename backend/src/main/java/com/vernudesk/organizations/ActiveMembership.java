package com.vernudesk.organizations;

import java.util.UUID;

/**
 * An active membership of an organization, as other modules see it: no email or other personal
 * data.
 *
 * @param role code of the organization role: {@code OWNER}, {@code ADMIN}, {@code AGENT} or
 *        {@code CUSTOMER}
 */
public record ActiveMembership(UUID membershipId, UUID userId, UUID organizationId, String role) {
}
