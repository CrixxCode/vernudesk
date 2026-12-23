import { Location } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { AuthService } from '../auth/auth.service';
import { initialsOf } from '../shell/navigation';
import { AccountBar } from '../shared/account-bar';
import { focusFirstInvalid } from '../shared/focus-first-invalid';
import { Icon } from '../shared/icon';
import { MIN_PASSWORD_LENGTH, notBlank, passwordPolicy } from '../shared/password-rules';
import { UNREACHABLE_MESSAGE, detailOf, statusOf } from '../shared/problem';
import { RoleChip } from '../shared/role-chip';
import { InvitationLink, InvitationPreview, InvitationsService, parseInvitationFragment } from './invitations.service';

/**
 * What the person has to do to accept, derived from the invitation and the current session:
 * - `register`: no account uses the invited address; choose a name and a password.
 * - `sign-in`: an account exists and nobody is signed in; enter its password.
 * - `confirm`: signed in with the invited account.
 * - `other-account`: signed in with another account; sign out first.
 */
type Step = 'register' | 'sign-in' | 'confirm' | 'other-account';

/**
 * Invitation acceptance (VD-S1-08, VD-S1-09, ADR-0007). The link carries the organization and the
 * token in its fragment; both stay in memory only and the fragment is removed from the address
 * bar at once, so the token does not linger in the history.
 */
@Component({
  selector: 'vd-accept-invitation-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, RouterLink, Icon, AccountBar, RoleChip],
  templateUrl: './accept-invitation.page.html',
  host: { class: 'vd-task' },
})
export class AcceptInvitationPage implements OnInit {
  protected readonly auth = inject(AuthService);
  private readonly invitations = inject(InvitationsService);
  private readonly router = inject(Router);
  private readonly location = inject(Location);
  private readonly route = inject(ActivatedRoute);
  private readonly formBuilder = inject(NonNullableFormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  private link: InvitationLink | null = null;
  protected readonly preview = signal<InvitationPreview | null>(null);
  protected readonly invalid = signal(false);
  protected readonly alreadyMemberOf = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly showPassword = signal(false);
  protected readonly initialsOf = initialsOf;
  protected readonly minPasswordLength = MIN_PASSWORD_LENGTH;

  protected readonly registerForm = this.formBuilder.group({
    displayName: ['', [Validators.required, Validators.maxLength(200), notBlank]],
    password: ['', [Validators.required, passwordPolicy]],
  });
  protected readonly signInForm = this.formBuilder.group({
    password: ['', Validators.required],
  });
  private readonly newPassword = toSignal(this.registerForm.controls.password.valueChanges, { initialValue: '' });
  /** Live feedback on the length rule while typing; the server checks the policy again. */
  protected readonly passwordLongEnough = computed(() => [...(this.newPassword() ?? '')].length >= MIN_PASSWORD_LENGTH);

  protected readonly step = computed<Step | null>(() => {
    const invitation = this.preview();
    if (!invitation) {
      return null;
    }
    const account = this.auth.account();
    if (account) {
      return account.email.toLowerCase() === invitation.email.toLowerCase() ? 'confirm' : 'other-account';
    }
    return invitation.accountExists ? 'sign-in' : 'register';
  });

  ngOnInit(): void {
    // A second link pasted while this page is open only changes the fragment, so the component is
    // reused: load every fragment the router reports, not only the first one.
    this.route.fragment.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((fragment) => {
      if (fragment !== null || !this.link) {
        void this.load(fragment);
      }
    });
  }

  private async load(fragment: string | null): Promise<void> {
    this.link = parseInvitationFragment(fragment);
    this.location.replaceState(this.location.path(false).split('#')[0]);
    this.preview.set(null);
    this.invalid.set(false);
    this.alreadyMemberOf.set(null);
    this.error.set(null);
    this.registerForm.reset();
    this.signInForm.reset();
    if (!this.link) {
      this.invalid.set(true);
      return;
    }
    const link = this.link;
    try {
      const preview = await this.invitations.preview(link);
      if (this.link === link) {
        this.preview.set(preview);
      }
    } catch (error) {
      if (this.link !== link) {
        return;
      }
      if (statusOf(error) === 404) {
        this.invalid.set(true);
      } else {
        this.error.set(UNREACHABLE_MESSAGE);
      }
    }
  }

  /** New account: accept with name and password, then sign in with them. */
  protected async register(): Promise<void> {
    const invitation = this.preview();
    if (!invitation || this.registerForm.invalid) {
      this.registerForm.markAllAsTouched();
      focusFirstInvalid(this.host.nativeElement, this.registerForm);
      return;
    }
    const { displayName, password } = this.registerForm.getRawValue();
    await this.run(async (link) => {
      const accepted = await this.invitations.accept(link, { displayName: displayName.trim(), password });
      await this.auth.signIn(invitation.email, password);
      return accepted.organizationId;
    });
  }

  /** Existing account: sign in with its password, then accept from that session. */
  protected async signInAndAccept(): Promise<void> {
    const invitation = this.preview();
    if (!invitation || this.signInForm.invalid) {
      this.signInForm.markAllAsTouched();
      focusFirstInvalid(this.host.nativeElement, this.signInForm);
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.auth.signIn(invitation.email, this.signInForm.getRawValue().password);
    } catch (error) {
      this.signInForm.reset();
      this.error.set(
        statusOf(error) === 401 ? $localize`Incorrect password for this account. Check it and try again.` : UNREACHABLE_MESSAGE,
      );
      this.busy.set(false);
      return;
    }
    this.busy.set(false);
    await this.confirm();
  }

  /** Signed in with the invited account: accept. */
  protected async confirm(): Promise<void> {
    await this.run(async (link) => (await this.invitations.accept(link)).organizationId);
  }

  protected async signOut(): Promise<void> {
    this.busy.set(true);
    await this.auth.signOut().catch(() => undefined);
    this.busy.set(false);
  }

  protected passwordToggleLabel(): string {
    return this.showPassword() ? $localize`Hide password` : $localize`Show password`;
  }

  protected fieldError(form: 'register' | 'sign-in', control: string): boolean {
    const field = form === 'register' ? this.registerForm.get(control) : this.signInForm.get(control);
    return !!field && field.invalid && field.touched;
  }

  private async run(action: (link: InvitationLink) => Promise<string>): Promise<void> {
    if (!this.link || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      const organizationId = await action(this.link);
      await this.router.navigate(['/o', organizationId], { replaceUrl: true });
    } catch (error) {
      const status = statusOf(error);
      if (status === 404) {
        this.preview.set(null);
        this.invalid.set(true);
      } else if (status === 409) {
        this.alreadyMemberOf.set(this.link.organizationId);
      } else if (status === 400) {
        this.error.set(detailOf(error) ?? $localize`Check the details and try again.`);
      } else {
        this.error.set(UNREACHABLE_MESSAGE);
      }
    } finally {
      this.busy.set(false);
    }
  }
}
