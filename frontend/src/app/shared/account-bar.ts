import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Router } from '@angular/router';

import { AuthService } from '../auth/auth.service';
import { Icon } from './icon';

/** Who is signed in, and the way out. Shown under every screen that needs a session. */
@Component({
  selector: 'vd-account-bar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icon],
  template: `
    <span class="who">
      <vd-icon name="user" [size]="16" />
      <span>Signed in as <strong>{{ auth.account()?.email }}</strong></span>
    </span>
    <button class="vd-button vd-button--quiet" type="button" [disabled]="signingOut()" (click)="signOut()">
      <vd-icon name="log-out" [size]="16" />
      Sign out
    </button>
  `,
  styles: `
    :host {
      display: flex;
      flex-direction: column;
      align-items: flex-start;
      gap: var(--vd-space-1);
      padding-top: var(--vd-space-4);
      border-top: 1px solid var(--vd-border);
      color: var(--vd-text-muted);
      font-size: var(--vd-font-label);
    }
    .who {
      display: inline-flex;
      align-items: center;
      gap: var(--vd-space-2);
      min-width: 0;
      overflow-wrap: anywhere;
    }
    /* Keeps the 44px touch target while the icon lines up with the text above. */
    .vd-button--quiet {
      margin-inline-start: calc(-1 * var(--vd-space-3));
    }
    strong {
      color: var(--vd-text);
      font-weight: 500;
    }
  `,
})
export class AccountBar {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  protected readonly signingOut = signal(false);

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
