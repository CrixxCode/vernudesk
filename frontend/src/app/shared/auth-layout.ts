import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';

import { ProductIllustration } from './product-illustration';

/**
 * Frame of the screens used before entering an organization: sign-in, organization choice and
 * invitation acceptance. Based on the reference mockup (docs/design/login_mockup.png): brand
 * panel on the left, the screen's task on the right. The frame stays in place between these
 * screens, so only the right panel changes when navigating.
 */
@Component({
  selector: 'vd-auth-layout',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterOutlet, ProductIllustration],
  styleUrl: './auth-layout.css',
  template: `
    <div class="stage">
      <div class="card">
        <section class="brand" aria-label="VernuDesk">
          <picture>
            <source srcset="/brand/logo-dark.svg" media="(prefers-color-scheme: dark)" />
            <img class="brand__logo" src="/brand/logo-light.svg" alt="VernuDesk" width="176" height="40" />
          </picture>
          <p class="brand__headline">Support, made <span class="brand__accent">smarter.</span></p>
          <p class="brand__lead">Manage support, knowledge and AI-assisted resolution in one workspace.</p>
          <vd-product-illustration class="brand__art" />
        </section>
        <main class="task">
          <div class="task__content">
            <router-outlet />
          </div>
        </main>
      </div>
    </div>
  `,
})
export class AuthLayout {}
