import { DOCUMENT } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, input, model, output, signal, viewChild } from '@angular/core';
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
  imports: [ReactiveFormsModule, Icon, TicketFiles],
  host: { style: 'display: block', '(window:beforeunload)': 'warnIfDraft($event)' },
  template: `
    <form class="composer" [class.is-internal]="internal()" (submit)="$event.preventDefault(); submit()" novalidate aria-label="Reply">
      @if (staff()) {
        <div class="composer__tabs" role="group" aria-label="Message type">
          <button
            type="button"
            [attr.aria-pressed]="!internal()"
            [disabled]="closed()"
            [title]="closed() ? 'A closed ticket accepts internal notes only' : ''"
            (click)="setMode('PUBLIC')"
          >
            <vd-icon name="message" [size]="15" />{{ requesterName() ? 'Reply to customer' : 'Public reply' }}
          </button>
          <button type="button" [attr.aria-pressed]="internal()" (click)="setMode('INTERNAL')">
            <vd-icon name="lock" [size]="15" />Internal note
          </button>
        </div>
      }
      <label class="vd-visually-hidden" for="compose-body">{{ internal() ? 'Internal note' : 'Reply' }}</label>
      <textarea
        id="compose-body"
        [formControl]="body"
        [maxLength]="bodyMax"
        [placeholder]="placeholder()"
        [attr.aria-invalid]="error() ? true : null"
        [attr.aria-describedby]="error() ? 'compose-error compose-hint' : 'compose-hint'"
        (keydown)="onKeydown($event)"
      ></textarea>
      @if (error(); as message) {
        <p class="vd-error-text composer__error" id="compose-error">{{ message }}</p>
      }
      <vd-ticket-files #fileField class="composer__files" variant="inline" [(files)]="files" />
      <div class="composer__foot">
        <button class="vd-icon-button" type="button" aria-label="Attach files" title="Attach files" (click)="fileField.pick()">
          <vd-icon name="paperclip" [size]="18" />
        </button>
        <span class="composer__hint" id="compose-hint">{{ hint() }}</span>
        <kbd class="vd-hide-mobile" translate="no" title="Ctrl + Enter">Ctrl ↵</kbd>
        <button class="vd-action composer__send" type="submit" [disabled]="busy()">
          @if (busy()) {
            <span class="vd-spinner" aria-hidden="true"></span>
          }
          {{ internal() ? 'Add note' : 'Send reply' }}
        </button>
      </div>
    </form>
  `,
  styles: `
    .composer {
      margin-top: 20px;
      border: 1px solid var(--vd-border-control);
      border-radius: 10px;
      background: var(--vd-surface);
      transition:
        border-color var(--vd-duration-fast) var(--vd-ease-out),
        background-color var(--vd-duration-fast) var(--vd-ease-out);
    }
    .composer:focus-within {
      outline: 2px solid var(--vd-focus);
      outline-offset: 1px;
    }
    .composer.is-internal {
      border-color: color-mix(in srgb, var(--vd-warning) 55%, var(--vd-border));
      background: color-mix(in srgb, var(--vd-warning) 5%, var(--vd-surface));
    }
    .composer.is-internal:focus-within {
      outline-color: var(--vd-warning);
    }
    .composer__tabs {
      display: flex;
      gap: 2px;
      padding: 6px 6px 0;
    }
    .composer__tabs button {
      display: inline-flex;
      align-items: center;
      gap: 6px;
      height: 30px;
      padding: 0 10px;
      border: 0;
      border-radius: 6px;
      background: none;
      color: var(--vd-text-muted);
      font-size: var(--vd-font-label);
      font-weight: 500;
      cursor: pointer;
    }
    .composer__tabs button:hover:not(:disabled) {
      background: var(--vd-hover);
      color: var(--vd-text);
    }
    .composer__tabs button:disabled {
      cursor: not-allowed;
      opacity: 0.5;
    }
    .composer__tabs button[aria-pressed='true'] {
      background: color-mix(in srgb, var(--vd-text) 7%, transparent);
      color: var(--vd-text);
    }
    .composer.is-internal .composer__tabs button[aria-pressed='true'] {
      background: color-mix(in srgb, var(--vd-warning) 14%, transparent);
      color: color-mix(in srgb, var(--vd-warning) 80%, var(--vd-text));
    }
    textarea {
      display: block;
      width: 100%;
      min-height: 96px;
      max-height: 320px;
      padding: 10px 14px;
      border: 0;
      outline: 0;
      background: none;
      color: var(--vd-text);
      font: inherit;
      font-size: var(--vd-font-body);
      line-height: 1.55;
      resize: vertical;
    }
    textarea::placeholder {
      color: var(--vd-text-muted);
    }
    .composer__error {
      margin: 0;
      padding: 0 14px 8px;
    }
    .composer__files {
      padding: 0 12px;
    }
    .composer__files:has(li) {
      padding-bottom: 10px;
    }
    .composer__foot {
      display: flex;
      align-items: center;
      gap: 8px;
      padding: 8px 8px 8px 6px;
      border-top: 1px solid var(--vd-border);
    }
    .composer__hint {
      flex: 1;
      min-width: 0;
      color: var(--vd-text-muted);
      font-size: var(--vd-font-caption);
    }
    .composer.is-internal .composer__hint {
      color: color-mix(in srgb, var(--vd-warning) 80%, var(--vd-text));
    }
    .composer__send {
      height: 32px;
    }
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

  /** A closed ticket only takes internal notes, whatever the last choice was. */
  protected readonly internal = computed(() => this.staff() && (this.closed() || this.mode() === 'INTERNAL'));
  protected readonly placeholder = computed(() =>
    this.internal()
      ? 'Add a note for your team…'
      : this.staff() && this.requesterName()
        ? `Reply to ${this.requesterName()}…`
        : 'Write a reply…',
  );
  protected readonly hint = computed(() => {
    if (this.staff() && this.closed()) {
      return 'This ticket is closed. You can still add internal notes.';
    }
    if (this.internal()) {
      return 'Only staff can see internal notes.';
    }
    if (!this.staff()) {
      return 'The support team will see your reply.';
    }
    return this.requesterName() ? `${this.requesterName()} will see this reply.` : 'Everyone who works on this ticket will see this reply.';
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
      this.error.set(this.internal() ? 'Write the note before adding it.' : 'Write a reply before sending it.');
      this.focus();
      return;
    }
    this.error.set(null);
    this.send.emit({ body: text, visibility: this.internal() ? 'INTERNAL' : 'PUBLIC', files: this.files() });
  }
}
