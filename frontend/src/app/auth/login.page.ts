import { ChangeDetectionStrategy, Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';

import { focusFirstInvalid } from '../shared/focus-first-invalid';
import { Icon } from '../shared/icon';
import { UNREACHABLE_MESSAGE, statusOf } from '../shared/problem';
import { AfterSignIn } from './after-sign-in';
import { AuthService } from './auth.service';

/** Sign-in (VD-S1-09), following the reference mockup. */
@Component({
  selector: 'vd-login-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, Icon],
  templateUrl: './login.page.html',
  host: { class: 'vd-task' },
})
export class LoginPage {
  private readonly auth = inject(AuthService);
  private readonly afterSignIn = inject(AfterSignIn);
  private readonly route = inject(ActivatedRoute);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  protected readonly form = inject(NonNullableFormBuilder).group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', Validators.required],
  });
  protected readonly submitting = signal(false);
  protected readonly showPassword = signal(false);
  /** Password reset does not exist yet (no outgoing email until Sprint 5): the link explains it. */
  protected readonly showResetNote = signal(false);
  protected readonly error = signal<string | null>(null);
  /** Shown under the password field: a common cause of "incorrect password". */
  protected readonly capsLock = signal(false);
  private readonly errorBox = viewChild<ElementRef<HTMLElement>>('errorBox');

  protected async submit(): Promise<void> {
    if (this.submitting()) {
      return;
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      focusFirstInvalid(this.host.nativeElement, this.form);
      return;
    }
    this.submitting.set(true);
    this.error.set(null);
    const { email, password } = this.form.getRawValue();
    try {
      await this.auth.signIn(email.trim(), password);
      await this.afterSignIn.navigate(this.route.snapshot.queryParamMap.get('returnUrl'));
    } catch (error) {
      this.error.set(
        statusOf(error) === 401 ? $localize`Incorrect email or password. Check both and try again.` : UNREACHABLE_MESSAGE,
      );
      this.form.controls.password.reset();
      queueMicrotask(() => this.errorBox()?.nativeElement.focus());
    } finally {
      this.submitting.set(false);
    }
  }

  protected trackCapsLock(event: KeyboardEvent): void {
    this.capsLock.set(event.getModifierState?.('CapsLock') ?? false);
  }

  protected passwordToggleLabel(): string {
    return this.showPassword() ? $localize`Hide password` : $localize`Show password`;
  }

  protected passwordDescription(): string | null {
    const ids = [this.showError('password') ? 'login-password-error' : '', this.capsLock() ? 'login-caps-lock' : ''];
    return ids.filter(Boolean).join(' ') || null;
  }

  protected showError(control: 'email' | 'password'): boolean {
    const field = this.form.controls[control];
    return field.invalid && field.touched;
  }
}
