import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';

import { AuthService } from '../auth/auth.service';
import { ActiveOrganization } from '../shell/active-organization';
import { avatarToneOf, initialsOf } from '../shell/navigation';
import { Icon } from '../shared/icon';
import { UNREACHABLE_MESSAGE, statusOf } from '../shared/problem';
import { RoleChip } from '../shared/role-chip';
import { OrganizationMember, OrganizationRole, OrganizationsService } from './organizations.service';

const ROLE_ORDER: Record<OrganizationRole, number> = { OWNER: 0, ADMIN: 1, AGENT: 2, CUSTOMER: 3 };

type LoadState = 'loading' | 'ready' | 'forbidden' | 'failed';

/**
 * Active members of the open organization (`members:read`: OWNER, ADMIN and AGENT). A role
 * without the permission gets 403 from the server, whatever the sidebar showed. The list is
 * ordered by role and then by name, for reading only.
 */
@Component({
  selector: 'vd-members-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, Icon, RoleChip],
  template: `
    <div class="vd-page">
      <header class="vd-page-head">
        <div>
          <h1>
            Members
            @if (sorted(); as list) {
              <span class="vd-count">{{ list.length }}<span class="vd-visually-hidden"> members</span></span>
            }
          </h1>
          <p>People with access to {{ active.organization()?.name }} and their role here.</p>
        </div>
      </header>

      @switch (state()) {
        @case ('ready') {
          <div class="vd-table-wrap">
            <table class="vd-table">
              <caption class="vd-visually-hidden">Members of {{ active.organization()?.name }}</caption>
              <thead>
                <tr>
                  <th scope="col">Name</th>
                  <th scope="col">Role</th>
                </tr>
              </thead>
              <tbody>
                @for (member of sorted(); track member.userId) {
                  <tr>
                    <td>
                      <span class="vd-person">
                        <span class="vd-avatar vd-avatar--row" [attr.data-tone]="avatarToneOf(member.displayName)" aria-hidden="true">
                          {{ initialsOf(member.displayName) }}
                        </span>
                        <strong class="name" translate="no">{{ member.displayName }}</strong>
                        @if (member.userId === auth.account()?.id) {
                          <span class="vd-tag">You</span>
                        }
                      </span>
                    </td>
                    <td><vd-role-chip [role]="member.role" /></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        }
        @case ('forbidden') {
          <div class="vd-empty vd-empty--quiet">
            <span class="vd-empty__icon"><vd-icon name="lock" [size]="22" /></span>
            <h2>Members are visible to the team only</h2>
            <p>Your role in {{ active.organization()?.name }} doesn't include the member list.</p>
            <div class="vd-empty__actions">
              <a class="vd-action vd-action--secondary" routerLink="..">Back to Home</a>
            </div>
          </div>
        }
        @case ('failed') {
          <div class="vd-alert" role="alert">
            <vd-icon name="alert" [size]="18" />
            <span>{{ unreachable }}</span>
          </div>
          <div class="retry">
            <button class="vd-action vd-action--secondary" type="button" (click)="reload()">
              <vd-icon name="refresh" [size]="16" />
              Try again
            </button>
          </div>
        }
        @default {
          <div class="vd-table-wrap" aria-busy="true">
            <p class="vd-visually-hidden" role="status">Loading members…</p>
            <table class="vd-table" aria-hidden="true">
              <tbody>
                @for (width of placeholders; track $index) {
                  <tr>
                    <td>
                      <span class="vd-person">
                        <span class="vd-skeleton vd-skeleton--circle"></span>
                        <span class="vd-skeleton" [style.width.px]="width"></span>
                      </span>
                    </td>
                    <td><span class="vd-skeleton" style="width: 64px"></span></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        }
      }
    </div>
  `,
  styles: `
    .name {
      font-weight: 500;
    }
    .vd-person {
      gap: 10px;
    }
    .retry {
      margin-top: var(--vd-space-3);
    }
  `,
})
export class MembersPage {
  protected readonly active = inject(ActiveOrganization);
  protected readonly auth = inject(AuthService);
  private readonly organizations = inject(OrganizationsService);

  protected readonly members = signal<OrganizationMember[] | null>(null);
  protected readonly state = signal<LoadState>('loading');
  protected readonly sorted = computed(() => {
    const members = this.members();
    return members
      ? [...members].sort(
          (a, b) => ROLE_ORDER[a.role] - ROLE_ORDER[b.role] || a.displayName.localeCompare(b.displayName),
        )
      : null;
  });
  protected readonly initialsOf = initialsOf;
  protected readonly avatarToneOf = avatarToneOf;
  protected readonly unreachable = UNREACHABLE_MESSAGE;
  protected readonly placeholders = [140, 112, 160, 96];

  constructor() {
    effect(() => {
      const organizationId = this.active.organization()?.id;
      if (organizationId) {
        untracked(() => void this.load(organizationId));
      }
    });
  }

  protected reload(): void {
    const organizationId = this.active.organization()?.id;
    if (organizationId) {
      void this.load(organizationId);
    }
  }

  private async load(organizationId: string): Promise<void> {
    this.members.set(null);
    this.state.set('loading');
    try {
      this.members.set(await this.organizations.members(organizationId));
      this.state.set('ready');
    } catch (error) {
      const status = statusOf(error);
      if (status === 403) {
        this.state.set('forbidden');
      } else if (status !== 401) {
        this.state.set('failed');
      }
    }
  }
}
