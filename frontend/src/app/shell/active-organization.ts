import { Injectable, computed, signal } from '@angular/core';

import { AccountOrganization } from '../organizations/organizations.service';
import { RoleCapabilities, capabilitiesOf } from './navigation';

/**
 * The organization the shell has open, shared with the pages inside it. Provided by
 * OrganizationShell, so each shell has its own. The id comes from the server's answer to
 * `GET /api/organizations/{id}`, never from the address bar alone.
 */
@Injectable()
export class ActiveOrganization {
  private readonly current = signal<AccountOrganization | null>(null);

  readonly organization = this.current.asReadonly();
  readonly capabilities = computed<RoleCapabilities | null>(() => {
    const organization = this.current();
    return organization ? capabilitiesOf(organization.role) : null;
  });

  set(organization: AccountOrganization): void {
    this.current.set(organization);
  }

  /** The open organization; pages are only rendered once it is known. */
  require(): AccountOrganization {
    const organization = this.current();
    if (!organization) {
      throw new Error('No organization is open');
    }
    return organization;
  }
}
