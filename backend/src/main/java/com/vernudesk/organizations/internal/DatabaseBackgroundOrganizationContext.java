package com.vernudesk.organizations.internal;

import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.vernudesk.organizations.BackgroundOrganizationContext;
import com.vernudesk.organizations.OrganizationNotFoundException;

/**
 * {@link BackgroundOrganizationContext} on top of {@link OrganizationDatabaseContext}. The
 * organization is read after binding, because its row is only visible with its own context.
 */
@Component
class DatabaseBackgroundOrganizationContext implements BackgroundOrganizationContext {

	private final OrganizationDatabaseContext databaseContext;
	private final OrganizationRepository organizations;

	DatabaseBackgroundOrganizationContext(OrganizationDatabaseContext databaseContext,
			OrganizationRepository organizations) {
		this.databaseContext = databaseContext;
		this.organizations = organizations;
	}

	@Override
	public void bind(UUID organizationId) {
		Objects.requireNonNull(organizationId, "organizationId must not be null");
		databaseContext.bind(organizationId);
		var active = organizations.findById(organizationId)
			.filter(organization -> organization.getStatus() == OrganizationStatus.ACTIVE)
			.isPresent();
		if (!active) {
			throw new OrganizationNotFoundException();
		}
	}
}
