import { ChangeDetectionStrategy, Component } from '@angular/core';

import { Icon } from './icon';

/**
 * Decorative miniature of the workspace (sidebar, request list, assistant panel), as in the
 * reference mockup. Hidden from assistive technology: it carries no information.
 */
@Component({
  selector: 'vd-product-illustration',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icon],
  styleUrl: './product-illustration.css',
  host: { 'aria-hidden': 'true' },
  template: `
    <div class="device">
      <div class="rail">
        <img class="rail__mark" src="/brand/symbol-dark.svg" alt="" width="14" height="14" />
        @for (item of navigation; track $index) {
          <span class="rail__item" [class.rail__item--active]="$first"></span>
        }
      </div>
      <div class="board">
        <div class="board__bar">
          <span class="line line--title"></span>
          <span class="dot"></span><span class="dot"></span><span class="chip chip--brand"></span>
        </div>
        @for (row of rows; track $index) {
          <div class="row">
            <span class="ring"></span>
            <span class="line" [style.width.%]="row.width"></span>
            <span class="line line--short"></span>
            <span class="chip" [attr.data-tone]="row.tone"></span>
          </div>
        }
      </div>
      <div class="assistant">
        <span class="assistant__spark"><vd-icon name="sparkles" [size]="14" /></span>
        <span class="line"></span>
        <span class="line line--short"></span>
        <span class="assistant__answer">
          <span class="line"></span>
          <span class="line line--short"></span>
        </span>
      </div>
    </div>
  `,
})
export class ProductIllustration {
  protected readonly navigation = [0, 1, 2, 3];
  protected readonly rows = [
    { width: 48, tone: 'info' },
    { width: 40, tone: 'warning' },
    { width: 52, tone: 'success' },
    { width: 36, tone: 'warning' },
    { width: 44, tone: 'neutral' },
  ];
}
