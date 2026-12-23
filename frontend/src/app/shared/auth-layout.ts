import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';

import { LanguageSwitch } from '../i18n/language-switch';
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
  imports: [RouterOutlet, ProductIllustration, LanguageSwitch],
  host: { class: 'block' },
  template: `
    <div class="vd-auth-scene grid min-h-dvh grid-cols-[minmax(0,54fr)_minmax(0,46fr)] bg-[var(--task-bg)] max-lg:grid-cols-[1fr] max-lg:grid-rows-[auto_1fr]">
      <section
        class="relative isolate flex min-h-dvh flex-col overflow-hidden bg-[linear-gradient(180deg,var(--panel-from),var(--panel-to))] px-[clamp(40px,5vw,80px)] pt-[clamp(40px,6vh,64px)] pb-0 max-lg:min-h-0 max-lg:p-6"
        aria-label="VernuDesk"
      >
        <svg class="pointer-events-none absolute inset-0 -z-1 size-full max-lg:hidden" viewBox="0 0 425 586" preserveAspectRatio="none" aria-hidden="true">
          <defs>
            <linearGradient id="vd-hill" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0" style="stop-color: var(--hill-top)" />
              <stop offset="1" style="stop-color: var(--hill-bottom)" />
            </linearGradient>
          </defs>
          <path class="fill-[var(--hill-back)]" d="M110 300 C 200 205, 300 140, 425 100 L425 586 L110 586 Z" />
          <path
            class="fill-[url(#vd-hill)]"
            d="M0 345 C 45 318, 90 300, 128 304 C 170 309, 205 340, 250 348 C 298 342, 345 302, 388 297 C 404 296, 416 300, 425 305 L425 586 L0 586 Z"
          />
          <path class="fill-none stroke-[color:var(--hill-rim)] stroke-[1.2] [vector-effect:non-scaling-stroke]" d="M0 345 C 45 318, 90 300, 128 304 C 170 309, 205 340, 250 348 C 298 342, 345 302, 388 297 C 404 296, 416 300, 425 305" />
        </svg>

        <img class="block h-auto w-[clamp(170px,13vw,220px)] dark:hidden" src="/brand/logo-light.svg" alt="VernuDesk" width="190" height="43" />
        <img class="hidden h-auto w-[clamp(170px,13vw,220px)] dark:block" src="/brand/logo-dark.svg" alt="VernuDesk" width="190" height="43" />
        <p
          class="mt-[clamp(40px,8vh,88px)] text-[length:clamp(40px,4vw,64px)] leading-[1.02] font-bold tracking-[-0.022em] text-[color:var(--headline)] max-lg:hidden"
         i18n>Support,<br />made <span class="text-[color:var(--accent-word)]">smarter.</span></p>
        <p class="mt-[clamp(18px,2.5vh,28px)] text-[length:clamp(16px,1.2vw,19px)] leading-[1.45] text-[color:var(--lead)] max-lg:hidden" i18n>Manage support, knowledge and<br />AI-assisted resolution in one workspace.</p>
        <!-- Product window low in the panel, partly covered by the front swoosh. -->
        <vd-product-illustration
          class="absolute top-[56%] left-[11%] z-1 w-[min(66%,620px)] animate-[vd-art-in_calc(var(--vd-duration-enter)_+_240ms)_var(--vd-ease-out)_120ms_both] max-lg:hidden"
        />

        <svg class="pointer-events-none absolute inset-0 z-2 size-full max-lg:hidden" viewBox="0 0 425 586" preserveAspectRatio="none" aria-hidden="true">
          <defs>
            <linearGradient id="vd-swoosh" x1="0" y1="1" x2="1" y2="0">
              <stop offset="0" style="stop-color: var(--swoosh-start)" />
              <stop offset="1" style="stop-color: var(--swoosh-end)" />
            </linearGradient>
          </defs>
          <path class="fill-[url(#vd-swoosh)]" d="M90 586 C 240 572, 350 530, 425 462 L425 586 Z" />
          <path class="fill-none stroke-[color:var(--swoosh-rim)] stroke-[1.6] [vector-effect:non-scaling-stroke]" d="M90 586 C 240 572, 350 530, 425 462" />
        </svg>
      </section>
      <main class="grid place-items-center px-8 py-12 max-lg:place-items-start max-lg:px-6 max-lg:py-8">
        <div class="w-[min(100%,360px)] max-lg:w-[min(100%,400px)]">
          <router-outlet />
          <vd-language-switch class="mt-10" />
        </div>
      </main>
    </div>
  `,
})
export class AuthLayout {}
