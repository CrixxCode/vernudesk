import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';

import { ProductIllustration } from './product-illustration';

/**
 * Full-screen frame of the screens used before entering an organization: sign-in, organization
 * choice and invitation acceptance. Styled after the reference mockup
 * (docs/design/login_mockup.png), used as a guide: brand panel with layered hills and the product
 * window on the left, the screen's task on the right. The frame stays in place between these
 * screens, so only the right panel changes.
 */
@Component({
  selector: 'vd-auth-layout',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterOutlet, ProductIllustration],
  styleUrl: './auth-layout.css',
  template: `
    <div class="screen">
      <section class="brand" aria-label="VernuDesk">
        <svg class="brand__hills" viewBox="0 0 425 586" preserveAspectRatio="none" aria-hidden="true">
          <defs>
            <linearGradient id="vd-hill" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0" style="stop-color: var(--hill-top)" />
              <stop offset="1" style="stop-color: var(--hill-bottom)" />
            </linearGradient>
          </defs>
          <path class="hill hill--back" d="M110 300 C 200 205, 300 140, 425 100 L425 586 L110 586 Z" />
          <path
            class="hill hill--middle"
            d="M0 345 C 45 318, 90 300, 128 304 C 170 309, 205 340, 250 348 C 298 342, 345 302, 388 297 C 404 296, 416 300, 425 305 L425 586 L0 586 Z"
          />
          <path class="hill-rim" d="M0 345 C 45 318, 90 300, 128 304 C 170 309, 205 340, 250 348 C 298 342, 345 302, 388 297 C 404 296, 416 300, 425 305" />
        </svg>

        <img class="brand__logo brand__logo--light" src="/brand/logo-light.svg" alt="VernuDesk" width="190" height="43" />
        <img class="brand__logo brand__logo--dark" src="/brand/logo-dark.svg" alt="VernuDesk" width="190" height="43" />
        <p class="brand__headline">Support,<br />made <span class="brand__accent">smarter.</span></p>
        <p class="brand__lead">Manage support, knowledge and<br />AI-assisted resolution in one workspace.</p>
        <vd-product-illustration class="brand__art" />

        <svg class="brand__swoosh" viewBox="0 0 425 586" preserveAspectRatio="none" aria-hidden="true">
          <defs>
            <linearGradient id="vd-swoosh" x1="0" y1="1" x2="1" y2="0">
              <stop offset="0" style="stop-color: var(--swoosh-start)" />
              <stop offset="1" style="stop-color: var(--swoosh-end)" />
            </linearGradient>
          </defs>
          <path class="swoosh" d="M90 586 C 240 572, 350 530, 425 462 L425 586 Z" />
          <path class="swoosh-rim" d="M90 586 C 240 572, 350 530, 425 462" />
        </svg>
      </section>
      <main class="task">
        <div class="task__content">
          <router-outlet />
        </div>
      </main>
    </div>
  `,
})
export class AuthLayout {}
