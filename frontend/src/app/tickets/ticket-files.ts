import { ChangeDetectionStrategy, Component, ElementRef, input, model, signal, viewChild } from '@angular/core';

import { Icon } from '../shared/icon';
import { FILE_ACCEPT, FILE_RULE, checkFiles, fileSize, isImage } from './ticket-rules';

/**
 * Files chosen for a ticket or a reply, before they are sent. Checks extension, size and count
 * in the browser (ADR-0009) so a wrong file is caught early; the server checks the content again.
 * `dropzone` shows its own button and the rules; `inline` leaves the button to the host, which
 * calls `pick()`.
 */
@Component({
  selector: 'vd-ticket-files',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icon],
  host: { style: 'display: block' },
  template: `
    <input #picker class="vd-visually-hidden" type="file" multiple tabindex="-1" aria-hidden="true" [accept]="accept" (change)="add(picker)" />
    @if (variant() === 'dropzone') {
      <div class="dropzone" role="group" [attr.aria-labelledby]="labelledBy() || null">
        <button class="vd-action vd-action--secondary" type="button" (click)="pick()">
          <vd-icon name="paperclip" [size]="15" />
          Add files
        </button>
        <span>{{ rule }}</span>
      </div>
    }
    @if (files().length) {
      <ul class="vd-files" aria-label="Files to attach">
        @for (file of files(); track $index) {
          <li>
            <span class="vd-file">
              <vd-icon [name]="isImage(file.name) ? 'image' : 'file'" [size]="16" />
              <span class="vd-file__name">{{ file.name }}</span>
              <span class="vd-file__size">{{ fileSize(file.size) }}</span>
              <button class="vd-file__remove" type="button" [attr.aria-label]="'Remove ' + file.name" (click)="remove($index)">
                <vd-icon name="x" [size]="14" />
              </button>
            </span>
          </li>
        }
      </ul>
    }
    @if (errors().length) {
      <ul class="vd-file-errors" role="alert">
        @for (error of errors(); track $index) {
          <li>{{ error }}</li>
        }
      </ul>
    }
  `,
  styles: `
    .dropzone {
      display: flex;
      align-items: center;
      gap: var(--vd-space-3);
      padding: 14px;
      border: 1px dashed var(--vd-border-control);
      border-radius: var(--vd-radius-card);
      color: var(--vd-text-muted);
      font-size: var(--vd-font-label);
    }
    .dropzone .vd-action {
      flex: none;
      height: 32px;
    }
    @media (max-width: 760px) {
      .dropzone {
        flex-direction: column;
        align-items: flex-start;
      }
    }
  `,
})
export class TicketFiles {
  readonly files = model<File[]>([]);
  readonly variant = input<'dropzone' | 'inline'>('dropzone');
  readonly labelledBy = input<string>('');

  protected readonly errors = signal<string[]>([]);
  protected readonly accept = FILE_ACCEPT;
  protected readonly rule = FILE_RULE;
  protected readonly fileSize = fileSize;
  protected readonly isImage = isImage;
  private readonly picker = viewChild.required<ElementRef<HTMLInputElement>>('picker');

  pick(): void {
    this.picker().nativeElement.click();
  }

  /** Forget the errors, after the files were sent or discarded. */
  clearErrors(): void {
    this.errors.set([]);
  }

  protected add(input: HTMLInputElement): void {
    const { accepted, errors } = checkFiles(this.files(), Array.from(input.files ?? []));
    this.files.update((files) => [...files, ...accepted]);
    this.errors.set(errors);
    input.value = '';
  }

  protected remove(index: number): void {
    this.files.update((files) => files.filter((_, position) => position !== index));
    this.errors.set([]);
  }
}
