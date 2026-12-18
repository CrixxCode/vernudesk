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
  template: `
    <span class="vd-avatar who__avatar" [attr.data-tone]="avatarToneOf(auth.account()?.displayName)" aria-hidden="true">
      {{ initialsOf(auth.account()?.displayName) }}
    </span>
    <span class="who">
      <span class="vd-visually-hidden">Signed in as</span>
      <strong translate="no">{{ auth.account()?.displayName }}</strong>
      <span class="who__email" translate="no">{{ auth.account()?.email }}</span>
    </span>
    <button class="vd-button vd-button--quiet" type="button" [disabled]="signingOut()" (click)="signOut()">
      <vd-icon name="log-out" [size]="16" />
      Sign out
    </button>
  `,
  styles: `
    :host {
      display: flex;
      align-items: center;
      gap: var(--vd-space-3);
      padding-top: var(--vd-space-4);
      border-top: 1px solid var(--vd-border);
      font-size: var(--vd-font-label);
    }
    .who__avatar {
      width: 32px;
      height: 32px;
      font-size: 12px;
    }
    .who {
      display: grid;
      flex: 1;
      min-width: 0;
    }
    strong {
      overflow: hidden;
      color: var(--vd-text);
      font-weight: 500;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
    .who__email {
      overflow-wrap: anywhere;
      color: var(--vd-text-muted);
    }
    /* Keeps the 44px touch target while lining up with the right edge. */
    .vd-button--quiet {
      flex: none;
      margin-inline-end: calc(-1 * var(--vd-space-3));
    }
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
