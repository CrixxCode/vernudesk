import { ChangeDetectionStrategy, Component, effect, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { AccountBar } from '../shared/account-bar';
import { Icon } from '../shared/icon';
import { UNREACHABLE_MESSAGE, statusOf } from '../shared/problem';
import { AccountOrganization, OrganizationsService, roleLabel } from './organizations.service';

/**
 * Landing screen of an organization. Provisional (VD-S1-09): it confirms where the account is and
 * with which role until the Application Shell exists (VD-S1-10, P-17). The backend decides access:
 * an organization the account cannot open answers 404 and the person goes back to the picker.
 */
@Component({
  selector: 'vd-organization-home-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, Icon, AccountBar],
  host: { class: 'vd-task' },
  template: `
    @if (organization(); as current) {
      <span class="mark"><vd-icon name="building" [size]="22" /></span>
      <h1 class="vd-page-title">{{ current.name }}</h1>
      <p class="vd-page-lead">
        You're signed in as <span class="vd-role">{{ roleLabel(current.role) }}</span> in this organization.
        Requests, knowledge and the assistant will appear here.
      </p>
      <a class="switch" routerLink="/organizations">Switch organization</a>
    } @else if (error(); as message) {
      <div class="vd-alert" role="alert">
        <vd-icon name="alert" [size]="18" />
        <span>{{ message }}</span>
      </div>
      <a class="switch" routerLink="/organizations">Back to your organizations</a>
    } @else {
      <p class="loading" role="status"><span class="vd-spinner" aria-hidden="true"></span> Opening organization…</p>
    }
    <vd-account-bar />
  `,
  styles: `
    .mark {
      display: grid;
      place-items: center;
      width: 48px;
      height: 48px;
      border-radius: var(--vd-radius-modal);
      background: var(--vd-accent-subtle);
      color: var(--vd-accent-on-subtle);
    }
    .switch {
      justify-self: start;
      font-weight: 500;
    }
    .loading {
      display: flex;
      align-items: center;
      gap: var(--vd-space-2);
      color: var(--vd-text-muted);
    }
  `,
})
export class OrganizationHomePage {
  /** From the route (`/o/:organizationId`). Never trusted: the backend checks the membership. */
  readonly organizationId = input.required<string>();

  private readonly organizations = inject(OrganizationsService);
  private readonly router = inject(Router);
  protected readonly organization = signal<AccountOrganization | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly roleLabel = roleLabel;

  constructor() {
    effect(() => void this.load(this.organizationId()));
  }

  private async load(organizationId: string): Promise<void> {
    this.organization.set(null);
    this.error.set(null);
    try {
      this.organization.set(await this.organizations.get(organizationId));
    } catch (error) {
      const status = statusOf(error);
      if (status === 404 || status === 400) {
        await this.router.navigate(['/organizations'], {
          replaceUrl: true,
          state: { notice: "That organization isn't available to your account." },
        });
      } else if (status !== 401) {
        this.error.set(UNREACHABLE_MESSAGE);
      }
    }
  }
}
