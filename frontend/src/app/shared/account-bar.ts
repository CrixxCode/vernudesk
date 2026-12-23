import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Router } from '@angular/router';

import { AuthService } from '../auth/auth.service';
import { avatarToneOf, initialsOf } from '../shell/navigation';
import { Icon } from './icon';

/** Who is signed in, and the way out. Shown under every screen that needs a session. */
@Component({
  selector: 'vd-account-bar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icon],
  host: { class: 'flex items-center gap-3 border-t border-line pt-4 text-label' },
  template: `
    <span class="vd-avatar size-8 text-[12px]" [attr.data-tone]="avatarToneOf(auth.account()?.displayName)" aria-hidden="true">
      {{ initialsOf(auth.account()?.displayName) }}
    </span>
    <span class="grid min-w-0 flex-1">
      <span class="vd-visually-hidden" i18n>Signed in as</span>
      <strong class="truncate font-medium text-fg" translate="no">{{ auth.account()?.displayName }}</strong>
      <span class="wrap-anywhere text-muted" translate="no">{{ auth.account()?.email }}</span>
    </span>
    <!-- The negative margin keeps the 44px touch target while lining up with the right edge. -->
    <button class="vd-button vd-button--quiet -me-3 flex-none" type="button" [disabled]="signingOut()" (click)="signOut()">
      <vd-icon name="log-out" [size]="16" />
      <ng-container i18n>Sign out</ng-container>
    </button>
  `,
})
export class AccountBar {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  protected readonly signingOut = signal(false);
  protected readonly initialsOf = initialsOf;
  protected readonly avatarToneOf = avatarToneOf;

  protected async signOut(): Promise<void> {
    this.signingOut.set(true);
    try {
      await this.auth.signOut();
    } finally {
      this.signingOut.set(false);
      await this.router.navigate(['/login']);
    }
  }
}
