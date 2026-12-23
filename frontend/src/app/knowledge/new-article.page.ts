import { DOCUMENT, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { Router, RouterLink } from '@angular/router';

import { ActiveOrganization } from '../shell/active-organization';
import { knowledgeLabel } from '../shell/navigation';
import { ShellCrumb } from '../shell/shell-crumb';
import { Icon } from '../shared/icon';
import { UNREACHABLE_MESSAGE, detailOf, statusOf } from '../shared/problem';
import { BODY_MAX, CreatedDocumentState, TITLE_MAX, notBlank } from './knowledge-rules';
import { DocumentVisibility, KnowledgeService } from './knowledge.service';
import { VisibilityChoice } from './visibility-choice';

/**
 * New article (VD-S3-07), for those who manage the library. It is created as a draft, internal
 * unless shared with customers, and waits to be indexed. The server checks the permission and
 * the limits again; someone without `knowledge:manage` who reaches this address sees why they
 * can't use it, and the server would answer 403 anyway.
 */
@Component({
  selector: 'vd-new-article-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '(window:beforeunload)': 'warnIfUnsaved($event)' },
  imports: [DecimalPipe, ReactiveFormsModule, RouterLink, Icon, VisibilityChoice],
  template: `
    <div class="vd-page">
      <a class="vd-back" routerLink=".."><vd-icon name="arrow-left" [size]="16" />{{ libraryLabel() }}</a>
      @if (manager()) {
        <header class="vd-page-head">
          <div>
            <h1 id="vd-page-title" tabindex="-1">New article</h1>
            <p>Write it here and publish it when it is ready.</p>
          </div>
        </header>

        <form class="grid max-w-[760px] gap-5" [formGroup]="form" (ngSubmit)="submit()" novalidate>
          @if (errors().length) {
            <div class="vd-error-summary" id="new-article-errors" role="alert" tabindex="-1" aria-labelledby="new-article-errors-title">
              <h2 id="new-article-errors-title">Check {{ errors().length === 1 ? 'this field' : 'these fields' }}</h2>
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
            <label class="vd-label" for="article-title">Title</label>
            <input
              class="vd-input"
              id="article-title"
              name="title"
              formControlName="title"
              autocomplete="off"
              [maxLength]="titleMax"
              [attr.aria-invalid]="invalid('title')"
              [attr.aria-describedby]="invalid('title') ? 'article-title-error article-title-help' : 'article-title-help'"
            />
            @if (invalid('title')) {
              <p class="vd-error-text" id="article-title-error">{{ messageFor('title') }}</p>
            }
            <div class="vd-help">
              <span id="article-title-help">What the reader is looking for, like “Reset your password”.</span>
              <span class="vd-counter" aria-hidden="true">{{ titleLength() }}/{{ titleMax }}</span>
            </div>
          </div>

          <div>
            <label class="vd-label" for="article-body">Text</label>
            <textarea
              class="vd-textarea min-h-[280px]"
              id="article-body"
              name="body"
              formControlName="body"
              [maxLength]="bodyMax"
              [attr.aria-invalid]="invalid('body')"
              [attr.aria-describedby]="invalid('body') ? 'article-body-error article-body-help' : 'article-body-help'"
            ></textarea>
            @if (invalid('body')) {
              <p class="vd-error-text" id="article-body-error">{{ messageFor('body') }}</p>
            }
            <div class="vd-help">
              <span id="article-body-help">Plain text. Leave a blank line between paragraphs.</span>
              <span class="vd-counter" aria-hidden="true">{{ bodyLength() | number }}/{{ bodyMax | number }}</span>
            </div>
          </div>

          <vd-visibility-choice name="article-visibility" [(value)]="visibility" />

          <div class="flex gap-2">
            <button class="vd-action" type="submit" [disabled]="submitting()">
              @if (submitting()) {
                <span class="vd-spinner" aria-hidden="true"></span>
              }
              Create draft
            </button>
            <a class="vd-action vd-action--ghost" routerLink="..">Cancel</a>
          </div>
        </form>
      } @else {
        <div class="vd-empty vd-empty--quiet">
          <span class="vd-empty__icon"><vd-icon name="lock" [size]="22" /></span>
          <h1 class="mb-1 text-[16px] font-semibold text-fg focus:outline-none" id="vd-page-title" tabindex="-1">Only owners and administrators add documents</h1>
          <p>Your role in {{ active.organization()?.name }} can read the library, but not write in it.</p>
          <div class="vd-empty__actions">
            <a class="vd-action vd-action--secondary" routerLink="..">Back to {{ libraryLabel() }}</a>
          </div>
        </div>
      }
    </div>
  `,
})
export class NewArticlePage {
  protected readonly active = inject(ActiveOrganization);
  private readonly knowledge = inject(KnowledgeService);
  private readonly router = inject(Router);
  private readonly document = inject(DOCUMENT);
  private readonly crumb = inject(ShellCrumb);
  private readonly titleService = inject(Title);

  protected readonly titleMax = TITLE_MAX;
  protected readonly bodyMax = BODY_MAX;

  protected readonly form = inject(FormBuilder).nonNullable.group({
    title: ['', [Validators.required, Validators.maxLength(TITLE_MAX), notBlank]],
    body: ['', [Validators.required, Validators.maxLength(BODY_MAX), notBlank]],
  });
  protected readonly visibility = signal<DocumentVisibility>('INTERNAL');
  protected readonly submitting = signal(false);
  protected readonly serverError = signal<string | null>(null);
  private readonly attempted = signal(false);
  private readonly values = signal(this.form.getRawValue());

  protected readonly manager = computed(() => this.active.capabilities()?.manageKnowledge ?? false);
  protected readonly libraryLabel = computed(() => {
    const organization = this.active.organization();
    return organization ? knowledgeLabel(organization.role) : 'Knowledge';
  });
  protected readonly titleLength = computed(() => this.values().title.length);
  protected readonly bodyLength = computed(() => this.values().body.length);
  protected readonly errors = computed(() => {
    this.values();
    if (!this.attempted()) {
      return [];
    }
    return (['title', 'body'] as const)
      .filter((field) => this.form.controls[field].invalid)
      .map((field) => ({ field: `article-${field}`, message: this.messageFor(field) }));
  });

  constructor() {
    this.form.valueChanges.subscribe(() => this.values.set(this.form.getRawValue()));
    this.crumb.set('New article');
    this.titleService.setTitle('New article · VernuDesk');
    inject(DestroyRef).onDestroy(() => this.crumb.set(null));
    // The first field, or the heading that explains why there is no form.
    effect(() => {
      const manager = this.manager();
      untracked(() => setTimeout(() => this.document.querySelector<HTMLElement>(manager ? '#article-title' : '#vd-page-title')?.focus()));
    });
  }

  protected invalid(field: 'title' | 'body'): boolean {
    this.values();
    return this.attempted() && this.form.controls[field].invalid;
  }

  protected messageFor(field: 'title' | 'body'): string {
    if (field === 'title') {
      return this.form.controls.title.hasError('maxlength') ? 'Keep the title under 200 characters.' : 'Enter a title.';
    }
    return this.form.controls.body.hasError('maxlength') ? 'Keep the text under 100,000 characters.' : 'Write the text of the article.';
  }

  /** Asks the browser to confirm leaving the page while the article is half written. */
  protected warnIfUnsaved(event: BeforeUnloadEvent): void {
    if (!this.submitting() && this.form.dirty) {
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
    if (this.form.invalid || this.submitting() || !organizationId) {
      setTimeout(() => this.document.querySelector<HTMLElement>('#new-article-errors')?.focus());
      return;
    }
    this.submitting.set(true);
    this.serverError.set(null);
    const { title, body } = this.form.getRawValue();
    try {
      const created = await this.knowledge.createArticle(organizationId, {
        title: title.trim(),
        body: body.trim(),
        visibility: this.visibility(),
      });
      const state: CreatedDocumentState = { notice: 'Draft created. Publish it when it is ready.' };
      this.form.markAsPristine();
      await this.router.navigate(['/o', organizationId, 'knowledge', created.id], { state });
    } catch (error) {
      const status = statusOf(error);
      if (status === 400 || status === 403) {
        this.serverError.set(detailOf(error) ?? 'The article could not be created. Check the details and try again.');
      } else if (status !== 401) {
        this.serverError.set(UNREACHABLE_MESSAGE);
      }
    } finally {
      this.submitting.set(false);
    }
  }
}
