import { ChangeDetectionStrategy, Component, inject } from '@angular/core';

import { Icon } from '../shared/icon';
import { LanguageService } from './language.service';

/**
 * Interface language before signing in (VD-049): the screens without the shell's account menu.
 * Each option names itself in its own language; choosing one reloads the page (ADR-0012).
 */
@Component({
  selector: 'vd-language-switch',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icon],
  host: { class: 'flex items-center justify-center gap-2 text-muted' },
  template: `
    <vd-icon name="globe" [size]="16" />
    <div class="vd-segmented" role="group" aria-label="Language" i18n-aria-label>
      @for (option of language.options; track option.value) {
        <button
          type="button"
          [id]="'vd-language-switch-' + option.value"
          [attr.aria-pressed]="language.current === option.value"
          [attr.lang]="option.value"
          translate="no"
          (click)="language.change(option.value)"
        >
          {{ option.label }}
        </button>
      }
    </div>
  `,
})
export class LanguageSwitch {
  protected readonly language = inject(LanguageService);
}
