import { DatePipe, DOCUMENT } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { OrganizationRole, roleLabel } from '../organizations/organizations.service';
import { ActiveOrganization } from '../shell/active-organization';
import { avatarToneOf } from '../shell/navigation';
import { Icon } from '../shared/icon';
import { UNREACHABLE_MESSAGE, detailOf, statusOf } from '../shared/problem';
import { relativeTime } from '../shared/relative-time';
import { RoleChip } from '../shared/role-chip';
import { InvitationSummary, IssuedInvitation, OrganizationInvitationsService } from './organization-invitations.service';

type LoadState = 'loading' | 'ready' | 'forbidden' | 'failed';

/** What each invitable role does, shown under the role picker (matrix v1, ADR-0006). */
const ROLE_HINTS: Partial<Record<OrganizationRole, string>> = {
  ADMIN: $localize`Manages members and invitations, and works on requests.`,
  AGENT: $localize`Works on requests and sees the member list.`,
  CUSTOMER: $localize`Opens requests and follows only their own.`,
};

const NOTE_TIMEOUT_MS = 5000;

/**
 * Pending invitations of the open organization (VD-S1-08 through the shell, VD-S1-10). Reading
 * needs `invitations:read`; inviting and revoking `invitations:manage`, plus
 * `members:manage_admins` for ADMIN invitations. The buttons follow matrix v1, but the server
 * decides: its 400/403/409 answers are shown as they come.
 */
@Component({
  selector: 'vd-invitations-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, ReactiveFormsModule, RouterLink, Icon, RoleChip],
  templateUrl: './invitations.page.html',
})
export class InvitationsPage {
  protected readonly active = inject(ActiveOrganization);
  private readonly invitations = inject(OrganizationInvitationsService);
  private readonly document = inject(DOCUMENT);

  protected readonly list = signal<InvitationSummary[] | null>(null);
  protected readonly state = signal<LoadState>('loading');
  protected readonly formOpen = signal(false);
  protected readonly submitting = signal(false);
  protected readonly formError = signal<string | null>(null);
  protected readonly issued = signal<IssuedInvitation | null>(null);
  protected readonly copied = signal(false);
  protected readonly confirming = signal<string | null>(null);
  protected readonly revoking = signal<string | null>(null);
  protected readonly rowError = signal<string | null>(null);
  protected readonly note = signal<string | null>(null);
  protected readonly roleLabel = roleLabel;
  protected readonly avatarToneOf = avatarToneOf;
  protected readonly relativeTime = relativeTime;
  protected readonly unreachable = UNREACHABLE_MESSAGE;
  protected readonly placeholders = [180, 150, 200];

  protected readonly canManage = computed(() => this.active.capabilities()?.manageInvitations ?? false);
  protected readonly roleOptions = computed<OrganizationRole[]>(() =>
    this.active.capabilities()?.manageAdmins ? ['ADMIN', 'AGENT', 'CUSTOMER'] : ['AGENT', 'CUSTOMER'],
  );
  protected readonly pendingCount = computed(
    () => this.list()?.filter((invitation) => invitation.status === 'PENDING').length ?? null,
  );

  protected readonly form = inject(FormBuilder).nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    role: ['AGENT' as OrganizationRole, Validators.required],
  });
  private readonly attempted = signal(false);
  private readonly selectedRole = signal<OrganizationRole>('AGENT');
  protected readonly roleHint = computed(() => ROLE_HINTS[this.selectedRole()] ?? '');
  private noteTimer: ReturnType<typeof setTimeout> | undefined;

  constructor() {
    this.form.controls.role.valueChanges.subscribe((role) => this.selectedRole.set(role));
    inject(DestroyRef).onDestroy(() => clearTimeout(this.noteTimer));
    effect(() => {
      const organizationId = this.active.organization()?.id;
      if (organizationId) {
        untracked(() => {
          this.issued.set(null);
          this.formOpen.set(false);
          void this.load(organizationId);
        });
      }
    });
  }

  protected showEmailError(): boolean {
    return this.attempted() && this.form.controls.email.invalid;
  }

  /** ADMIN invitations are revocable only by roles that can manage admins. */
  protected canRevoke(invitation: InvitationSummary): boolean {
    return (
      this.canManage() &&
      invitation.status === 'PENDING' &&
      (invitation.role !== 'ADMIN' || (this.active.capabilities()?.manageAdmins ?? false))
    );
  }

  protected openForm(): void {
    this.formOpen.set(true);
    this.formError.set(null);
    this.attempted.set(false);
    this.focus('#invite-email');
  }

  protected closeForm(): void {
    this.formOpen.set(false);
    this.focus('#invite-open');
  }

  protected reload(): void {
    const organizationId = this.active.organization()?.id;
    if (organizationId) {
      void this.load(organizationId);
    }
  }

  protected async submit(): Promise<void> {
    this.attempted.set(true);
    const organizationId = this.active.organization()?.id;
    if (this.form.invalid || this.submitting() || !organizationId) {
      if (this.form.controls.email.invalid) {
        this.focus('#invite-email');
      }
      return;
    }
    this.submitting.set(true);
    this.formError.set(null);
    const { email, role } = this.form.getRawValue();
    try {
      const issued = await this.invitations.issue(organizationId, email.trim(), role);
      this.issued.set(issued);
      this.copied.set(false);
      this.formOpen.set(false);
      this.form.reset({ email: '', role });
      this.attempted.set(false);
      this.focus('#issued-copy');
      await this.load(organizationId, false);
    } catch (error) {
      this.formError.set(this.messageFor(error, $localize`Your role can't invite people with that role.`));
    } finally {
      this.submitting.set(false);
    }
  }

  protected async copyLink(url: string): Promise<void> {
    try {
      await navigator.clipboard.writeText(url);
      this.copied.set(true);
    } catch {
      // Without clipboard access the link stays selectable in its field.
      this.copied.set(false);
      this.document.querySelector<HTMLInputElement>('#issued-url')?.select();
    }
  }

  /** Two steps: the row asks first, and focus follows to the confirming button. */
  protected askRevoke(invitation: InvitationSummary): void {
    this.confirming.set(invitation.id);
    this.focus(`#revoke-confirm-${invitation.id}`);
  }

  protected cancelRevoke(invitation: InvitationSummary): void {
    this.confirming.set(null);
    this.focus(`#revoke-${invitation.id}`);
  }

  protected async revoke(invitation: InvitationSummary): Promise<void> {
    const organizationId = this.active.organization()?.id;
    if (!organizationId || this.revoking()) {
      return;
    }
    this.revoking.set(invitation.id);
    this.rowError.set(null);
    try {
      await this.invitations.revoke(organizationId, invitation.id);
      if (this.issued()?.invitation.id === invitation.id) {
        this.issued.set(null);
      }
      this.showNote($localize`Invitation for ${invitation.email}:email: revoked. Its link no longer works.`);
    } catch (error) {
      this.rowError.set(this.messageFor(error, $localize`Your role can't revoke that invitation.`));
    } finally {
      this.revoking.set(null);
      this.confirming.set(null);
      await this.load(organizationId, false);
    }
  }

  protected confirmRevokeLabel(invitation: InvitationSummary): string {
    return $localize`Confirm revoking the invitation for ${invitation.email}:email:`;
  }

  protected revokeLabel(invitation: InvitationSummary): string {
    return $localize`Revoke invitation for ${invitation.email}:email:`;
  }

  private showNote(message: string): void {
    clearTimeout(this.noteTimer);
    this.note.set(message);
    this.noteTimer = setTimeout(() => this.note.set(null), NOTE_TIMEOUT_MS);
  }

  private focus(selector: string): void {
    setTimeout(() => this.document.querySelector<HTMLElement>(selector)?.focus());
  }

  private async load(organizationId: string, showLoading = true): Promise<void> {
    if (showLoading) {
      this.list.set(null);
      this.state.set('loading');
    }
    try {
      this.list.set(await this.invitations.list(organizationId));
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

  private messageFor(error: unknown, forbidden: string): string | null {
    const status = statusOf(error);
    if (status === 401) {
      return null;
    }
    if (status === 403) {
      return detailOf(error) ?? forbidden;
    }
    if (status === 400 || status === 404 || status === 409) {
      return detailOf(error) ?? $localize`That invitation could not be saved. Check the details and try again.`;
    }
    return UNREACHABLE_MESSAGE;
  }
}
