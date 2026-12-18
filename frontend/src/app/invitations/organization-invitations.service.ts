import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { OrganizationRole } from '../organizations/organizations.service';

export type InvitationStatus = 'PENDING' | 'EXPIRED' | 'ACCEPTED' | 'REVOKED';

/** A pending invitation as the organization's members see it. Never carries the token. */
export interface InvitationSummary {
  id: string;
  email: string;
  role: OrganizationRole;
  status: InvitationStatus;
  expiresAt: string;
  createdAt: string;
}

/** Answer to creating an invitation: the only time the link is visible (VD-037). */
export interface IssuedInvitation {
  invitation: InvitationSummary;
  token: string;
  acceptUrl: string;
}

/**
 * Invitations of one organization (VD-S1-08). The server checks `invitations:read` /
 * `invitations:manage`, and `members:manage_admins` for ADMIN invitations.
 */
@Injectable({ providedIn: 'root' })
export class OrganizationInvitationsService {
  private readonly http = inject(HttpClient);

  list(organizationId: string): Promise<InvitationSummary[]> {
    return firstValueFrom(this.http.get<InvitationSummary[]>(this.base(organizationId)));
  }

  issue(organizationId: string, email: string, role: OrganizationRole): Promise<IssuedInvitation> {
    return firstValueFrom(this.http.post<IssuedInvitation>(this.base(organizationId), { email, role }));
  }

  revoke(organizationId: string, invitationId: string): Promise<void> {
    return firstValueFrom(
      this.http.delete<void>(`${this.base(organizationId)}/${encodeURIComponent(invitationId)}`),
    );
  }

  private base(organizationId: string): string {
    return `/api/organizations/${encodeURIComponent(organizationId)}/invitations`;
  }
}
