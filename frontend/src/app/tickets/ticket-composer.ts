import { DOCUMENT } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, input, model, output, signal, viewChild } from '@angular/core';
import { Toolbar, ToolbarWidget } from '@angular/aria/toolbar';
import { FormControl, ReactiveFormsModule } from '@angular/forms';

import { Icon } from '../shared/icon';
import { TicketFiles } from './ticket-files';
import { CommentVisibility } from './tickets.service';

const BODY_MAX = 20000;

export interface CommentDraft {
  body: string;
  visibility: CommentVisibility;
  files: File[];
}

/**
 * Where a reply or an internal note is written (VD-042). The staff choose between replying to
 * the customer and an internal note; a closed ticket accepts internal notes only. A customer
 * only replies. The host sends the draft and calls `clear()` once it is saved.
 */
@Component({
  selector: 'vd-ticket-composer',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, Toolbar, ToolbarWidget, Icon, TicketFiles],
  host: { class: 'block', '(window:beforeunload)': 'warnIfDraft($event)' },
  template: `
    <form
      class="composer group/composer mt-5 rounded-[10px] border border-line-control bg-surface transition-[border-color,background-color] duration-fast ease-out focus-within:outline-2 focus-within:outline-offset-1 focus-within:outline-focus [&.is-internal]:border-[color-mix(in_srgb,var(--vd-warning)_55%,var(--vd-border))] [&.is-internal]:bg-[color-mix(in_srgb,var(--vd-warning)_5%,var(--vd-surface))] [&.is-internal]:focus-within:outline-warning"
      [class.is-internal]="internal()"
      (submit)="$event.preventDefault(); submit()"
      novalidate
      aria-label="Reply"
      i18n-aria-label
    >
      @if (staff()) {
        <!-- A toolbar of two toggle buttons: both write in the same box, so they aren't tabs with panels. -->
        <div class="composer__tabs flex gap-0.5 px-1.5 pt-1.5" ngToolbar aria-label="Message type" i18n-aria-label>
          @for (option of modes; track option.value) {
            <button
              class="inline-flex h-[30px] cursor-pointer items-center gap-1.5 rounded-[6px] border-0 bg-transparent px-2.5 text-label font-medium text-muted hover:not-aria-disabled:bg-[var(--vd-hover)] hover:not-aria-disabled:text-fg aria-disabled:cursor-not-allowed aria-disabled:opacity-50 aria-pressed:bg-[color-mix(in_srgb,var(--vd-text)_7%,transparent)] aria-pressed:text-fg group-[.is-internal]/composer:aria-pressed:bg-[color-mix(in_srgb,var(--vd-warning)_14%,transparent)] group-[.is-internal]/composer:aria-pressed:text-[color-mix(in_srgb,var(--vd-warning)_80%,var(--vd-text))]"
              type="button"
              ngToolbarWidget
              [disabled]="option.value === 'PUBLIC' && closed()"
              [attr.aria-pressed]="internal() === (option.value === 'INTERNAL')"
              [title]="option.value === 'PUBLIC' && closed() ? closedPublicTitle : ''"
              (click)="setMode(option.value)"
            >
              @if (option.value === 'INTERNAL') {
                <vd-icon name="lock" [size]="15" /><ng-container i18n>Internal note</ng-container>
              } @else if (requesterName()) {
                <vd-icon name="message" [size]="15" /><ng-container i18n>Reply to customer</ng-container>
              } @else {
                <vd-icon name="message" [size]="15" /><ng-container i18n>Public reply</ng-container>
              }
            </button>
          }
        </div>
      }
      <label class="vd-visually-hidden" for="compose-body">
        @if (internal()) {
          <ng-container i18n>Internal note</ng-container>
        } @else {
          <ng-container i18n>Reply</ng-container>
        }
      </label>
      <textarea
        class="block max-h-80 min-h-24 w-full resize-y border-0 bg-transparent px-[14px] py-2.5 text-body leading-[1.55] text-fg outline-none placeholder:text-muted"
        id="compose-body"
        [formControl]="body"
        [maxLength]="bodyMax"
        [placeholder]="placeholder()"
        [attr.aria-invalid]="error() ? true : null"
        [attr.aria-describedby]="error() ? 'compose-error compose-hint' : 'compose-hint'"
        (keydown)="onKeydown($event)"
      ></textarea>
      @if (error(); as message) {
        <p class="vd-error-text m-0 px-[14px] pb-2" id="compose-error">{{ message }}</p>
      }
      <vd-ticket-files #fileField class="px-3 has-[li]:pb-2.5" variant="inline" [(files)]="files" />
      <div class="flex items-center gap-2 border-t border-line py-2 pr-2 pl-1.5">
        <button class="vd-icon-button" type="button" aria-label="Attach files" i18n-aria-label title="Attach files" i18n-title (click)="fileField.pick()">
          <vd-icon name="paperclip" [size]="18" />
        </button>
        <span
          class="min-w-0 flex-1 text-caption text-muted group-[.is-internal]/composer:text-[color-mix(in_srgb,var(--vd-warning)_80%,var(--vd-text))]"
          id="compose-hint"
          >{{ hint() }}</span
        >
        <kbd class="vd-kbd max-md:hidden" translate="no" title="Ctrl + Enter">Ctrl ↵</kbd>
        <button class="vd-action h-8" type="submit" [disabled]="busy()">
          @if (busy()) {
            <span class="vd-spinner" aria-hidden="true"></span>
          }
          @if (internal()) {
            <ng-container i18n>Add note</ng-container>
          } @else {
            <ng-container i18n>Send reply</ng-container>
          }
        </button>
      </div>
    </form>
  `,
})
export class TicketComposer {
  readonly staff = input(false);
  readonly closed = input(false);
  readonly requesterName = input('');
  readonly busy = input(false);
  readonly mode = model<CommentVisibility>('PUBLIC');
  readonly send = output<CommentDraft>();

  private readonly document = inject(DOCUMENT);
  private readonly fileField = viewChild.required<TicketFiles>('fileField');
  protected readonly body = new FormControl('', { nonNullable: true });
  protected readonly files = signal<File[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly bodyMax = BODY_MAX;
  protected readonly closedPublicTitle = $localize`A closed ticket accepts internal notes only`;
  protected readonly modes: readonly { value: CommentVisibility }[] = [{ value: 'PUBLIC' }, { value: 'INTERNAL' }];

  /** A closed ticket only takes internal notes, whatever the last choice was. */
  protected readonly internal = computed(() => this.staff() && (this.closed() || this.mode() === 'INTERNAL'));
  protected readonly placeholder = computed(() =>
    this.internal()
      ? $localize`Add a note for your team…`
      : this.staff() && this.requesterName()
        ? $localize`Reply to ${this.requesterName()}:name:…`
        : $localize`Write a reply…`,
  );
  protected readonly hint = computed(() => {
    if (this.staff() && this.closed()) {
      return $localize`This ticket is closed. You can still add internal notes.`;
    }
    if (this.internal()) {
      return $localize`Only staff can see internal notes.`;
    }
    if (!this.staff()) {
      return $localize`The support team will see your reply.`;
    }
    return this.requesterName()
      ? $localize`${this.requesterName()}:name: will see this reply.`
      : $localize`Everyone who works on this ticket will see this reply.`;
  });

  /** Empties the composer after the host saved the draft; the chosen mode stays. */
  clear(): void {
    this.body.reset('');
    this.files.set([]);
    this.error.set(null);
    this.fileField().clearErrors();
  }

  focus(): void {
    setTimeout(() => this.document.getElementById('compose-body')?.focus());
  }

  /** Asks the browser to confirm leaving the page while a reply is half written. */
  protected warnIfDraft(event: BeforeUnloadEvent): void {
    if (this.body.value.trim() || this.files().length) {
      event.preventDefault();
    }
  }

  protected setMode(mode: CommentVisibility): void {
    // The public reply stays focusable on a closed ticket (aria-disabled), so a click still arrives.
    if (mode === 'PUBLIC' && this.closed()) {
      return;
    }
    this.mode.set(mode);
    this.error.set(null);
  }

  protected onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && (event.ctrlKey || event.metaKey)) {
      event.preventDefault();
      this.submit();
    }
  }

  protected submit(): void {
    if (this.busy()) {
      return;
    }
    const text = this.body.value.trim();
    if (!text) {
      this.error.set(this.internal() ? $localize`Write the note before adding it.` : $localize`Write a reply before sending it.`);
      this.focus();
      return;
    }
    this.error.set(null);
    this.send.emit({ body: text, visibility: this.internal() ? 'INTERNAL' : 'PUBLIC', files: this.files() });
  }
}
