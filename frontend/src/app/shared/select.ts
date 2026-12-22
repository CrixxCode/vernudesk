import { OverlayModule } from '@angular/cdk/overlay';
import { Combobox, ComboboxPopup, ComboboxWidget } from '@angular/aria/combobox';
import { Listbox, Option } from '@angular/aria/listbox';
import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core';

import { Icon } from './icon';

export interface SelectOption {
  value: string;
  label: string;
}

/**
 * A single-choice select (VD-044): Angular Aria gives the combobox and listbox behaviour (arrows,
 * Home/End, typeahead, Enter, Escape, active descendant) and the CDK overlay places the list, so
 * it is never cut by the canvas. It looks like `.vd-select`. The value comes from the host and
 * `changed` reports the person's choice, so a refused change shows the old value again.
 */
@Component({
  selector: 'vd-select',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [OverlayModule, Combobox, ComboboxPopup, ComboboxWidget, Listbox, Option, Icon],
  host: { class: 'block' },
  template: `
    <div
      class="vd-select flex items-center select-none"
      ngCombobox
      #combobox="ngCombobox"
      [id]="inputId()"
      [disabled]="disabled()"
      [(expanded)]="expanded"
      [attr.aria-labelledby]="labelledBy() || null"
    >
      <span class="truncate">{{ selectedLabel() }}</span>
    </div>
    <ng-template ngComboboxPopup [combobox]="combobox">
      <ng-template
        cdkConnectedOverlay
        [cdkConnectedOverlayOrigin]="combobox.element"
        cdkConnectedOverlayUsePopover="inline"
        [cdkConnectedOverlayMatchWidth]="true"
        [cdkConnectedOverlayOffsetY]="4"
        [cdkConnectedOverlayOpen]="expanded()"
      >
        <div
          class="vd-listbox"
          ngComboboxWidget
          ngListbox
          #listbox="ngListbox"
          focusMode="activedescendant"
          selectionMode="explicit"
          [id]="inputId() + '-list'"
          [attr.aria-labelledby]="labelledBy() || null"
          [value]="[value()]"
          (valueChange)="choose($event, combobox.element)"
          [activeDescendant]="listbox.activeDescendant()"
        >
          @for (option of options(); track option.value) {
            <div class="vd-listbox__option" ngOption [value]="option.value" [label]="option.label">
              <span class="min-w-0 flex-1 truncate">{{ option.label }}</span>
              @if (option.value === value()) {
                <vd-icon class="vd-listbox__check" name="check" [size]="16" />
              }
            </div>
          }
        </div>
      </ng-template>
    </ng-template>
  `,
})
export class Select {
  /** The id of the trigger, which is what a test or a label points to. */
  readonly inputId = input.required<string>();
  readonly labelledBy = input('');
  readonly options = input.required<readonly SelectOption[]>();
  readonly value = input('');
  readonly disabled = input(false);
  readonly changed = output<string>();

  protected readonly expanded = signal(false);
  protected readonly selectedLabel = computed(() => this.options().find((option) => option.value === this.value())?.label ?? '');

  protected choose(values: readonly string[], trigger: HTMLElement): void {
    const [chosen] = values;
    this.expanded.set(false);
    // A click lands on the list, which then disappears: the focus goes back to the select.
    trigger.focus();
    if (chosen !== undefined && chosen !== this.value()) {
      this.changed.emit(chosen);
    }
  }
}
