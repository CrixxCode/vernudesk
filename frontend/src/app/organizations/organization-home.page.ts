import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';

import { AuthService } from '../auth/auth.service';
import { OrganizationInvitationsService } from '../invitations/organization-invitations.service';
import { ActiveOrganization } from '../shell/active-organization';
import { initialsOf } from '../shell/navigation';
import { Icon, IconName } from '../shared/icon';
import { RoleChip } from '../shared/role-chip';
import { OrganizationsService } from './organizations.service';

interface Upcoming {
  icon: IconName;
  title: string;
  text: string;
}

const STAFF_UPCOMING: Upcoming[] = [
  {
    icon: 'inbox',
    title: $localize`Requests`,
    text: $localize`Every request from the portal and email, with status, priority and assignee.`,
  },
  { icon: 'book', title: $localize`Knowledge base`, text: $localize`Articles and PDFs, internal or shared with customers.` },
  {
    icon: 'sparkles',
    title: $localize`Assistant`,
    text: $localize`Answers from the knowledge base your role can read, with sources.`,
  },
];

const CUSTOMER_UPCOMING: Upcoming[] = [
  { icon: 'inbox', title: $localize`Your requests`, text: $localize`Open a request and follow it until it is solved.` },
  { icon: 'book', title: $localize`Help center`, text: $localize`Articles the organization shares with its customers.` },
  { icon: 'sparkles', title: $localize`Assistant`, text: $localize`Ask a question and get an answer with its sources.` },
];

/**
 * Home of an organization inside the Application Shell (VD-S1-10): where the account is, with
 * which role, the sections that role can open with a figure for each, and what comes next.
 * The figures come from the same endpoints as the sections, so the server authorizes them too.
 */
@Component({
  selector: 'vd-organization-home-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, Icon, RoleChip],
  templateUrl: './organization-home.page.html',
})
export class OrganizationHomePage {
  protected readonly active = inject(ActiveOrganization);
  private readonly auth = inject(AuthService);
  private readonly organizations = inject(OrganizationsService);
  private readonly invitations = inject(OrganizationInvitationsService);

  protected readonly initialsOf = initialsOf;
  /** `undefined` while loading; `null` when the figure isn't available (the card stays). */
  protected readonly memberCount = signal<number | null | undefined>(undefined);
  protected readonly pendingCount = signal<number | null | undefined>(undefined);

  /** Empty without a display name: the greeting then goes alone. */
  protected readonly firstName = computed(() => (this.auth.account()?.displayName ?? '').trim().split(/\s+/)[0]);
  protected readonly greeting = greetingFor(new Date().getHours());
  protected readonly upcoming = computed(() =>
    this.active.capabilities()?.readMembers ? STAFF_UPCOMING : CUSTOMER_UPCOMING,
  );

  constructor() {
    effect(() => {
      const organization = this.active.organization();
      const can = this.active.capabilities();
      if (organization && can) {
        untracked(() => {
          this.memberCount.set(undefined);
          this.pendingCount.set(undefined);
          if (can.readMembers) {
            this.organizations
              .members(organization.id)
              .then((members) => this.memberCount.set(members.length))
              .catch(() => this.memberCount.set(null));
          }
          if (can.readInvitations) {
            this.invitations
              .list(organization.id)
              .then((list) => this.pendingCount.set(list.filter((item) => item.status === 'PENDING').length))
              .catch(() => this.pendingCount.set(null));
          }
        });
      }
    });
  }
}

export function greetingFor(hour: number): string {
  if (hour < 5 || hour >= 19) {
    return $localize`Good evening`;
  }
  return hour < 12 ? $localize`Good morning` : $localize`Good afternoon`;
}
