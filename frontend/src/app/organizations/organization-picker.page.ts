import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { Location } from '@angular/common';
import { RouterLink } from '@angular/router';

import { initialsOf } from '../shell/navigation';
import { AccountBar } from '../shared/account-bar';
import { Icon } from '../shared/icon';
import { UNREACHABLE_MESSAGE } from '../shared/problem';
import { RoleChip } from '../shared/role-chip';
import { AccountOrganization, OrganizationsService } from './organizations.service';

/** Choice of the organization to work in (VD-S1-09). Each role applies only to its organization. */
@Component({
  selector: 'vd-organization-picker-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, Icon, AccountBar, RoleChip],
  templateUrl: './organization-picker.page.html',
  styleUrl: './organization-picker.page.css',
  host: { class: 'vd-task' },
})
export class OrganizationPickerPage implements OnInit {
  private readonly organizationsService = inject(OrganizationsService);

  protected readonly organizations = signal<AccountOrganization[] | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly initialsOf = initialsOf;
  /** Message passed by a screen that could not open an organization. */
  protected readonly notice = signal<string | null>(noticeFrom(inject(Location).getState()));

  async ngOnInit(): Promise<void> {
    try {
      this.organizations.set(await this.organizationsService.list());
    } catch {
      this.error.set(UNREACHABLE_MESSAGE);
    }
  }
}

function noticeFrom(state: unknown): string | null {
  const notice = (state as { notice?: unknown } | null)?.notice;
  return typeof notice === 'string' ? notice : null;
}
