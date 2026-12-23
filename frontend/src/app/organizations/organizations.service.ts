import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

export type OrganizationRole = 'OWNER' | 'ADMIN' | 'AGENT' | 'CUSTOMER';

/** One organization of the signed-in account, with the role the account has there only. */
export interface AccountOrganization {
  id: string;
  slug: string;
  name: string;
  role: OrganizationRole;
}

/** An active member of an organization, as `GET /api/organizations/{id}/members` lists it (no email). */
export interface OrganizationMember {
  /** The membership in this organization: what ticket assignment expects. */
  membershipId: string;
  userId: string;
  displayName: string;
  role: OrganizationRole;
}

const ROLE_LABELS: Record<OrganizationRole, string> = {
  OWNER: $localize`Owner`,
  ADMIN: $localize`Admin`,
  AGENT: $localize`Agent`,
  CUSTOMER: $localize`Customer`,
};

export function roleLabel(role: OrganizationRole): string {
  return ROLE_LABELS[role] ?? role;
}

/**
 * Organizations of the signed-in account. The backend decides access (VD-S1-07): these calls
 * only read what the session is allowed to see.
 */
@Injectable({ providedIn: 'root' })
export class OrganizationsService {
  private readonly http = inject(HttpClient);

  list(): Promise<AccountOrganization[]> {
    return firstValueFrom(this.http.get<AccountOrganization[]>('/api/organizations'));
  }

  get(organizationId: string): Promise<AccountOrganization> {
    return firstValueFrom(
      this.http.get<AccountOrganization>(`/api/organizations/${encodeURIComponent(organizationId)}`),
    );
  }

  /** Requires `members:read` in that organization; 403 otherwise. */
  members(organizationId: string): Promise<OrganizationMember[]> {
    return firstValueFrom(
      this.http.get<OrganizationMember[]>(`/api/organizations/${encodeURIComponent(organizationId)}/members`),
    );
  }
}
