import { DOCUMENT } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { Router, RouterLink } from '@angular/router';

import { ActiveOrganization } from '../shell/active-organization';
import { knowledgeLabel } from '../shell/navigation';
import { ShellCrumb } from '../shell/shell-crumb';
import { Icon } from '../shared/icon';
import { UNREACHABLE_MESSAGE, detailOf, statusOf } from '../shared/problem';
import { fileSize } from '../tickets/ticket-rules';
import { CreatedDocumentState, PDF_RULE, TITLE_MAX, checkPdf, titleFromFile } from './knowledge-rules';
import { DocumentVisibility, KnowledgeService } from './knowledge.service';
import { VisibilityChoice } from './visibility-choice';

interface FieldError {
  field: string;
  message: string;
}

/**
 * Upload a PDF (VD-S3-07), for those who manage the library. The browser checks the name and the
 * size; the server reads the content, refuses anything that isn't a PDF of at most 20 MB and
 * extracts and indexes its text in the background. Without a title, the file name is used.
 */
@Component({
  selector: 'vd-upload-pdf-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '(window:beforeunload)': 'warnIfUnsaved($event)' },
  imports: [ReactiveFormsModule, RouterLink, Icon, VisibilityChoice],
  template: `
    <div class="vd-page">
      <a class="vd-back" routerLink=".."><vd-icon name="arrow-left" [size]="16" />{{ libraryLabel() }}</a>
      @if (manager()) {
        <header class="vd-page-head">
          <div>
            <h1 id="vd-page-title" tabindex="-1" i18n>Upload PDF</h1>
            <p i18n>The text of the PDF is extracted and indexed in the background.</p>
          </div>
        </header>

        <form class="grid max-w-[680px] gap-5" [formGroup]="form" (ngSubmit)="submit()" novalidate>
          @if (errors().length) {
            <div class="vd-error-summary" id="upload-pdf-errors" role="alert" tabindex="-1" aria-labelledby="upload-pdf-errors-title">
              <h2 id="upload-pdf-errors-title" i18n>{errors().length, plural, =1 {Check this field} other {Check these fields}}</h2>
              <ul>
                @for (error of errors(); track error.field) {
                  <li><a [href]="'#' + error.field" (click)="focusField($event, error.field)">{{ error.message }}</a></li>
                }
              </ul>
            </div>
          }
          @if (serverError(); as message) {
            <div class="vd-alert" role="alert">
              <vd-icon name="alert" [size]="18" />
              <span>{{ message }}</span>
            </div>
          }

          <div>
            <span class="vd-label" id="pdf-file-label" i18n>File</span>
            <input #picker class="vd-visually-hidden" type="file" accept=".pdf,application/pdf" tabindex="-1" aria-hidden="true" (change)="choose(picker)" />
            <div
              class="flex items-center gap-3 rounded-card border border-dashed p-[14px] text-label text-muted max-md:flex-col max-md:items-start"
              [class.border-line-control]="!fileError()"
              [class.border-danger]="fileError()"
            >
              <button
                class="vd-action vd-action--secondary h-8 flex-none"
                id="pdf-file"
                type="button"
                aria-labelledby="pdf-file-label pdf-file"
                [attr.aria-invalid]="fileError() ? 'true' : null"
                [attr.aria-describedby]="fileError() ? 'pdf-file-error pdf-file-help' : 'pdf-file-help'"
                (click)="picker.click()"
              >
                <vd-icon name="upload" [size]="15" />
                @if (file()) {
                  <ng-container i18n>Choose another file</ng-container>
                } @else {
                  <ng-container i18n>Choose a PDF</ng-container>
                }
              </button>
              <span id="pdf-file-help">{{ rule }}</span>
            </div>
            @if (fileError(); as message) {
              <p class="vd-error-text" id="pdf-file-error">{{ message }}</p>
            }
            @if (file(); as chosen) {
              <ul class="vd-files" aria-label="File to upload" i18n-aria-label>
                <li>
                  <span class="vd-file">
                    <vd-icon name="file" [size]="16" />
                    <span class="vd-file__name">{{ chosen.name }}</span>
                    <span class="vd-file__size">{{ fileSize(chosen.size) }}</span>
                    <button class="vd-file__remove" type="button" [attr.aria-label]="removeLabel(chosen.name)" (click)="removeFile()">
                      <vd-icon name="x" [size]="14" />
                    </button>
                  </span>
                </li>
              </ul>
            }
          </div>

          <div>
            <label class="vd-label" for="pdf-title" i18n>Title <small>(optional)</small></label>
            <input
              class="vd-input"
              id="pdf-title"
              name="title"
              formControlName="title"
              autocomplete="off"
              [maxLength]="titleMax"
              [placeholder]="titlePlaceholder()"
              [attr.aria-invalid]="titleInvalid()"
              [attr.aria-describedby]="titleInvalid() ? 'pdf-title-error pdf-title-help' : 'pdf-title-help'"
            />
            @if (titleInvalid()) {
              <p class="vd-error-text" id="pdf-title-error" i18n>Keep the title under 200 characters.</p>
            }
            <p class="vd-help" id="pdf-title-help" i18n>Left empty, the document takes the file’s name.</p>
          </div>

          <vd-visibility-choice name="pdf-visibility" [(value)]="visibility" />

          <div class="flex gap-2">
            <button class="vd-action" type="submit" [disabled]="submitting()">
              @if (submitting()) {
                <span class="vd-spinner" aria-hidden="true"></span>
                <ng-container i18n>Uploading…</ng-container>
              } @else {
                <ng-container i18n>Upload</ng-container>
              }
            </button>
            <a class="vd-action vd-action--ghost" routerLink=".." i18n>Cancel</a>
          </div>
        </form>
      } @else {
        <div class="vd-empty vd-empty--quiet">
          <span class="vd-empty__icon"><vd-icon name="lock" [size]="22" /></span>
          <h1 class="mb-1 text-[16px] font-semibold text-fg focus:outline-none" id="vd-page-title" tabindex="-1" i18n>Only owners and administrators add documents</h1>
          <p i18n>Your role in {{ active.organization()?.name }} can read the library, but not write in it.</p>
          <div class="vd-empty__actions">
            <a class="vd-action vd-action--secondary" routerLink=".." i18n>Back to {{ libraryLabel() }}</a>
          </div>
        </div>
      }
    </div>
  `,
})
export class UploadPdfPage {
  protected readonly active = inject(ActiveOrganization);
  private readonly knowledge = inject(KnowledgeService);
  private readonly router = inject(Router);
  private readonly document = inject(DOCUMENT);
  private readonly crumb = inject(ShellCrumb);
  private readonly titleService = inject(Title);

  protected readonly titleMax = TITLE_MAX;
  protected readonly rule = PDF_RULE;
  protected readonly fileSize = fileSize;

  protected readonly form = inject(FormBuilder).nonNullable.group({
    title: ['', [Validators.maxLength(TITLE_MAX)]],
  });
  protected readonly file = signal<File | null>(null);
  /** A file the browser refused when it was chosen; it shows at once. */
  private readonly pickError = signal<string | null>(null);
  protected readonly visibility = signal<DocumentVisibility>('INTERNAL');
  protected readonly submitting = signal(false);
  protected readonly serverError = signal<string | null>(null);
  private readonly attempted = signal(false);
  private readonly values = signal(this.form.getRawValue());

  protected readonly manager = computed(() => this.active.capabilities()?.manageKnowledge ?? false);
  protected readonly libraryLabel = computed(() => {
    const organization = this.active.organization();
    return organization ? knowledgeLabel(organization.role) : $localize`Knowledge`;
  });
  protected readonly titlePlaceholder = computed(() => {
    const file = this.file();
    return file ? titleFromFile(file.name) : $localize`Uses the file name…`;
  });
  protected readonly fileError = computed(() => this.pickError() ?? (this.attempted() && !this.file() ? $localize`Choose a PDF file.` : null));
  protected readonly titleInvalid = computed(() => {
    this.values();
    return this.attempted() && this.form.controls.title.invalid;
  });
  protected readonly errors = computed<FieldError[]>(() => {
    if (!this.attempted()) {
      return [];
    }
    const errors: FieldError[] = [];
    const fileError = this.fileError();
    if (fileError) {
      errors.push({ field: 'pdf-file', message: fileError });
    }
    if (this.titleInvalid()) {
      errors.push({ field: 'pdf-title', message: $localize`Keep the title under 200 characters.` });
    }
    return errors;
  });

  constructor() {
    this.form.valueChanges.subscribe(() => this.values.set(this.form.getRawValue()));
    this.crumb.set($localize`Upload PDF`);
    this.titleService.setTitle($localize`Upload PDF · VernuDesk`);
    inject(DestroyRef).onDestroy(() => this.crumb.set(null));
    effect(() => {
      const manager = this.manager();
      untracked(() => setTimeout(() => this.document.querySelector<HTMLElement>(manager ? '#pdf-file' : '#vd-page-title')?.focus()));
    });
  }

  protected choose(input: HTMLInputElement): void {
    const chosen = input.files?.[0];
    input.value = '';
    if (!chosen) {
      return;
    }
    const { file, error } = checkPdf(chosen);
    this.pickError.set(error);
    if (file) {
      this.file.set(file);
      this.serverError.set(null);
    }
  }

  protected removeLabel(name: string): string {
    return $localize`Remove ${name}:file:`;
  }

  protected removeFile(): void {
    this.file.set(null);
    this.pickError.set(null);
    this.document.getElementById('pdf-file')?.focus();
  }

  /** Asks the browser to confirm leaving the page with a file chosen but not sent. */
  protected warnIfUnsaved(event: BeforeUnloadEvent): void {
    if (!this.submitting() && (this.file() || this.form.dirty)) {
      event.preventDefault();
    }
  }

  protected focusField(event: Event, id: string): void {
    event.preventDefault();
    this.document.getElementById(id)?.focus();
  }

  protected async submit(): Promise<void> {
    this.attempted.set(true);
    this.values.set(this.form.getRawValue());
    const organizationId = this.active.organization()?.id;
    const file = this.file();
    if (!file || this.form.invalid || this.submitting() || !organizationId) {
      setTimeout(() => this.document.querySelector<HTMLElement>('#upload-pdf-errors')?.focus());
      return;
    }
    this.submitting.set(true);
    this.serverError.set(null);
    const title = this.form.getRawValue().title.trim();
    try {
      const created = await this.knowledge.uploadPdf(organizationId, {
        file,
        ...(title ? { title } : {}),
        visibility: this.visibility(),
      });
      const state: CreatedDocumentState = { notice: $localize`PDF uploaded as a draft. Its text is being indexed.` };
      this.file.set(null);
      this.form.markAsPristine();
      await this.router.navigate(['/o', organizationId, 'knowledge', created.id], { state });
    } catch (error) {
      const status = statusOf(error);
      if (status === 400 || status === 403 || status === 413) {
        this.serverError.set(detailOf(error) ?? $localize`The PDF could not be uploaded. Check the file and try again.`);
      } else if (status !== 401) {
        this.serverError.set(UNREACHABLE_MESSAGE);
      }
    } finally {
      this.submitting.set(false);
    }
  }
}
