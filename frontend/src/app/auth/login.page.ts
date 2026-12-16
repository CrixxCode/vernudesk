import { ChangeDetectionStrategy, Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';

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

  protected readonly form = inject(NonNullableFormBuilder).group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', Validators.required],
  });
  protected readonly submitting = signal(false);
  protected readonly showPassword = signal(false);
  /** Password reset does not exist yet (no outgoing email until Sprint 5): the link explains it. */
  protected readonly showResetNote = signal(false);
  protected readonly error = signal<string | null>(null);
  private readonly errorBox = viewChild<ElementRef<HTMLElement>>('errorBox');

  protected async submit(): Promise<void> {
    if (this.submitting()) {
      return;
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.submitting.set(true);
    this.error.set(null);
    const { email, password } = this.form.getRawValue();
    try {
      await this.auth.signIn(email.trim(), password);
      await this.afterSignIn.navigate(this.route.snapshot.queryParamMap.get('returnUrl'));
    } catch (error) {
      this.error.set(statusOf(error) === 401 ? 'Incorrect email or password.' : UNREACHABLE_MESSAGE);
      this.form.controls.password.reset();
      queueMicrotask(() => this.errorBox()?.nativeElement.focus());
    } finally {
      this.submitting.set(false);
    }
  }

  protected showError(control: 'email' | 'password'): boolean {
    const field = this.form.controls[control];
    return field.invalid && field.touched;
  }
}
