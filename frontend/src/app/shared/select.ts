import { OverlayModule } from '@angular/cdk/overlay';
import { Combobox, ComboboxPopup, ComboboxWidget } from '@angular/aria/combobox';
import { Listbox, Option } from '@angular/aria/listbox';
import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core';

import { Icon } from './icon';

export interface SelectOption {
  value: string;
  label: string;
  /** A second, quieter line under the label. */
  hint?: string;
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
  host: { '[class]': "name() ? 'inline-block' : 'block'" },
  template: `
    <div
      class="vd-select flex items-center select-none"
      [class.vd-select--filter]="name()"
      [attr.data-changed]="name() && changedFromDefault() ? 'true' : null"
      ngCombobox
      #combobox="ngCombobox"
      [id]="inputId()"
      [disabled]="disabled()"
      [(expanded)]="expanded"
      [attr.aria-labelledby]="labelId()"
    >
      @if (name()) {
        <span class="text-muted" [id]="inputId() + '-name'">{{ name() }}</span>
        <span class="font-medium">{{ selectedLabel() }}</span>
      } @else {
        <span class="truncate">{{ selectedLabel() }}</span>
      }
    </div>
    <ng-template ngComboboxPopup [combobox]="combobox">
      <ng-template
        cdkConnectedOverlay
        [cdkConnectedOverlayOrigin]="combobox.element"
        cdkConnectedOverlayUsePopover="inline"
        [cdkConnectedOverlayMatchWidth]="!name()"
        [cdkConnectedOverlayOffsetY]="4"
        [cdkConnectedOverlayOpen]="expanded()"
      >
        <div
          class="vd-listbox"
          [style.min-width.px]="name() ? 220 : null"
          ngComboboxWidget
          ngListbox
          #listbox="ngListbox"
          focusMode="activedescendant"
          selectionMode="explicit"
          [id]="inputId() + '-list'"
          [attr.aria-labelledby]="labelId()"
          [value]="[value()]"
          (valueChange)="choose($event, combobox.element)"
          [activeDescendant]="listbox.activeDescendant()"
        >
          @for (option of options(); track option.value) {
            <div class="vd-listbox__option" ngOption [value]="option.value" [label]="option.label">
              @if (option.hint) {
                <span class="min-w-0 flex-1">
                  <span class="block truncate">{{ option.label }}</span>
                  <small class="block text-caption font-normal text-muted">{{ option.hint }}</small>
                </span>
              } @else {
                <span class="min-w-0 flex-1 truncate">{{ option.label }}</span>
              }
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
  /**
   * A visible name inside the trigger, as in a filter bar: "Status  Open". It names the select,
   * the trigger takes the width of its text and the list may be wider than the trigger.
   */
  readonly name = input('');
  /** With a name: the value the filter starts at, so a changed filter stands out. */
  readonly defaultValue = input<string | null>(null);
  readonly options = input.required<readonly SelectOption[]>();
  readonly value = input('');
  readonly disabled = input(false);
  readonly changed = output<string>();

  protected readonly expanded = signal(false);
  protected readonly labelId = computed(() => this.labelledBy() || (this.name() ? `${this.inputId()}-name` : null));
  protected readonly changedFromDefault = computed(() => this.defaultValue() !== null && this.value() !== this.defaultValue());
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
