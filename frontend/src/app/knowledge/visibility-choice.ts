import { ChangeDetectionStrategy, Component, computed, input, model } from '@angular/core';

import { Icon } from '../shared/icon';
import { VISIBILITIES, VISIBILITY } from './knowledge-rules';
import { DocumentVisibility } from './knowledge.service';

/**
 * Who will read a new document: "Internal" or "Shared with customers", as native radio buttons
 * (arrow keys move between them). The explanation under them follows the choice.
 */
@Component({
  selector: 'vd-visibility-choice',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icon],
  host: { class: 'block' },
  template: `
    <fieldset class="m-0 border-0 p-0" [attr.aria-describedby]="name() + '-help'">
      <legend class="vd-label p-0" i18n>Visibility</legend>
      <div class="vd-segmented flex-wrap">
        @for (option of options; track option) {
          <label
            class="relative inline-flex h-8 cursor-pointer items-center gap-1.5 rounded-[6px] px-[14px] text-label font-medium text-muted has-checked:bg-surface has-checked:text-fg has-checked:shadow-[0_0_0_1px_var(--vd-border),0_1px_2px_rgb(12_13_18/0.06)] has-focus-visible:outline-2 has-focus-visible:outline-offset-1 has-focus-visible:outline-focus"
          >
            <input
              class="pointer-events-none absolute opacity-0"
              type="radio"
              [name]="name()"
              [id]="name() + '-' + option"
              [value]="option"
              [checked]="value() === option"
              (change)="value.set(option)"
            />
            <vd-icon [name]="labels[option].icon" [size]="14" />
            {{ labels[option].long }}
          </label>
        }
      </div>
      <p class="vd-help" [id]="name() + '-help'" i18n>{{ help() }} It stays a draft until you publish it.</p>
    </fieldset>
  `,
})
export class VisibilityChoice {
  readonly value = model<DocumentVisibility>('INTERNAL');
  /** The radio group's name and the prefix of its ids. */
  readonly name = input('visibility');

  protected readonly options = VISIBILITIES;
  protected readonly labels = VISIBILITY;
  protected readonly help = computed(() => VISIBILITY[this.value()].help);
}
