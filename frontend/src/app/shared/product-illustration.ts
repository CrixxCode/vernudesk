import { ChangeDetectionStrategy, Component } from '@angular/core';

/**
 * Decorative miniature of the workspace (navigation, request list, assistant panel), as in the
 * reference mockup. Hidden from assistive technology: it carries no information.
 */
@Component({
  selector: 'vd-product-illustration',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'vd-art-host block @container', 'aria-hidden': 'true' },
  template: `
    <div class="vd-art">
      <div class="vd-art__nav">
        <img class="vd-art__nav-mark" src="/brand/symbol-dark.svg" alt="" width="15" height="15" />
        @for (item of navigation; track $index) {
          <span class="vd-art__nav-item" [class.vd-art__nav-item--active]="$index === 1">
            <span class="vd-art__nav-icon"></span><span class="vd-art__bar" [style.width.%]="item"></span>
          </span>
        }
      </div>

      <div class="vd-art__list">
        <div class="vd-art__list-header">
          <div class="vd-art__list-titles">
            <span class="vd-art__bar vd-art__bar--crumb"></span>
            <span class="vd-art__bar vd-art__bar--title"></span>
            <span class="vd-art__bar vd-art__bar--subtitle"></span>
          </div>
          <span class="vd-art__dot"></span><span class="vd-art__dot"></span><span class="vd-art__pill"></span>
        </div>
        <span class="vd-art__search"></span>
        @for (row of rows; track $index) {
          <div class="vd-art__row">
            <span class="vd-art__ring-dot"></span>
            <span class="vd-art__bar" [style.width.%]="row.width"></span>
            <span class="vd-art__square"></span>
            <span class="vd-art__chip" [attr.data-tone]="row.tone"></span>
          </div>
        }
      </div>

      <div class="vd-art__assistant">
        <div class="vd-art__assistant-card">
          <svg class="vd-art__assistant-spark" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75"
            stroke-linecap="round" stroke-linejoin="round">
            <path d="M9.937 15.5A2 2 0 0 0 8.5 14.063l-6.135-1.582a.5.5 0 0 1 0-.962L8.5 9.936A2 2 0 0 0 9.937 8.5l1.582-6.135a.5.5 0 0 1 .963 0L14.063 8.5A2 2 0 0 0 15.5 9.937l6.135 1.581a.5.5 0 0 1 0 .964L15.5 14.063a2 2 0 0 0-1.437 1.437l-1.582 6.135a.5.5 0 0 1-.963 0z" />
            <path d="M20 3v4" />
            <path d="M22 5h-4" />
          </svg>
          <span class="vd-art__bar vd-art__bar--strong"></span>
          <span class="vd-art__bar"></span>
          <span class="vd-art__bar vd-art__bar--short"></span>
        </div>
        <span class="vd-art__bar"></span>
        <span class="vd-art__bar vd-art__bar--short"></span>
        <div class="vd-art__assistant-input"><span class="vd-art__bar vd-art__bar--short"></span><span class="vd-art__send"></span></div>
      </div>
    </div>
  `,
})
export class ProductIllustration {
  protected readonly navigation = [52, 46, 58, 40, 50];
  protected readonly rows = [
    { width: 30, tone: 'none' },
    { width: 36, tone: 'brand' },
    { width: 40, tone: 'warning' },
    { width: 32, tone: 'warning' },
    { width: 28, tone: 'success' },
  ];
}
