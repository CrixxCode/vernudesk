import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { OrganizationRole } from '../organizations/organizations.service';

/** The organization and token carried by an invitation link (VD-037). */
export interface InvitationLink {
  organizationId: string;
  token: string;
}

export interface InvitationPreview {
  organizationName: string;
  email: string;
  role: OrganizationRole;
  expiresAt: string;
  /** When true the person must sign in with that account instead of creating one. */
  accountExists: boolean;
}

export interface AcceptedInvitation {
  organizationId: string;
  userId: string;
  role: OrganizationRole;
}

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const TOKEN = /^[A-Za-z0-9_-]{43}$/;

/**
 * Reads `organization` and `token` from the link's fragment (`#organization=…&token=…`). The
 * fragment never reaches a server, so the token stays out of access logs.
 */
export function parseInvitationFragment(fragment: string | null | undefined): InvitationLink | null {
  if (!fragment) {
    return null;
  }
  const params = new URLSearchParams(fragment.startsWith('#') ? fragment.slice(1) : fragment);
  const organizationId = params.get('organization') ?? '';
  const token = params.get('token') ?? '';
  return UUID.test(organizationId) && TOKEN.test(token) ? { organizationId, token } : null;
}

/** Public invitation endpoints (VD-S1-08): the token in the body is the credential. */
@Injectable({ providedIn: 'root' })
export class InvitationsService {
  private readonly http = inject(HttpClient);

  preview(link: InvitationLink): Promise<InvitationPreview> {
    return firstValueFrom(this.http.post<InvitationPreview>('/api/invitations/preview', link));
  }

  /** `displayName` and `password` only when a new account is created. */
  accept(link: InvitationLink, newAccount?: { displayName: string; password: string }): Promise<AcceptedInvitation> {
    return firstValueFrom(
      this.http.post<AcceptedInvitation>('/api/invitations/accept', { ...link, ...newAccount }),
    );
  }
}
