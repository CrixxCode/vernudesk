import { DOCUMENT } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { Router, RouterLink } from '@angular/router';

import { ActiveOrganization } from '../shell/active-organization';
import { newTicketLabel, ticketsLabel } from '../shell/navigation';
import { ShellCrumb } from '../shell/shell-crumb';
import { Icon } from '../shared/icon';
import { UNREACHABLE_MESSAGE, detailOf, statusOf } from '../shared/problem';
import { TicketFiles } from './ticket-files';
import { PRIORITIES, PRIORITY_LABELS } from './ticket-rules';
import { TicketPriority, TicketsService } from './tickets.service';

const SUBJECT_MAX = 200;
const DESCRIPTION_MAX = 20000;

/** What the ticket page shows when it opens after creation. */
export interface CreatedTicketState {
  notice?: string;
  uploadError?: string;
}

/**
 * New ticket (staff) or new request (customer), VD-S2-06. The requester is always the signed-in
 * membership: the server takes it from the session. Only the staff choose the priority
 * (VD-040); a customer's request starts as MEDIUM. Files go up right after the ticket exists,
 * as files of the ticket itself.
 */
@Component({
  selector: 'vd-new-ticket-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '(window:beforeunload)': 'warnIfUnsaved($event)' },
  imports: [ReactiveFormsModule, RouterLink, Icon, TicketFiles],
  template: `
    <div class="vd-page">
      <a class="vd-back" routerLink=".."><vd-icon name="arrow-left" [size]="16" />{{ listLabel() }}</a>
      <header class="vd-page-head">
        <div>
          <h1 id="vd-page-title" tabindex="-1">{{ title() }}</h1>
          <p>
            @if (staff()) {
              <ng-container i18n>Log a request for the team. You will be its requester.</ng-container>
            } @else {
              <ng-container i18n>Describe what happened. The support team will answer you on this request.</ng-container>
            }
          </p>
        </div>
      </header>

      <form class="grid max-w-[680px] gap-5" [formGroup]="form" (ngSubmit)="submit()" novalidate>
        @if (errors().length) {
          <div class="vd-error-summary" id="new-ticket-errors" role="alert" tabindex="-1" aria-labelledby="new-ticket-errors-title">
            <h2 id="new-ticket-errors-title" i18n>{errors().length, plural, =1 {Check this field} other {Check these fields}}</h2>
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
          <label class="vd-label" for="ticket-subject" i18n>Subject</label>
          <input
            class="vd-input"
            id="ticket-subject"
            formControlName="subject"
            autocomplete="off"
            [maxLength]="subjectMax"
            [attr.aria-invalid]="invalid('subject')"
            [attr.aria-describedby]="invalid('subject') ? 'ticket-subject-error ticket-subject-help' : 'ticket-subject-help'"
          />
          @if (invalid('subject')) {
            <p class="vd-error-text" id="ticket-subject-error">{{ messageFor('subject') }}</p>
          }
          <div class="vd-help">
            <span id="ticket-subject-help" i18n>A short summary, like “Invoice PDF won't download”.</span>
            <span class="vd-counter" aria-hidden="true">{{ subjectLength() }}/{{ subjectMax }}</span>
          </div>
        </div>

        <div>
          <label class="vd-label" for="ticket-description" i18n>Description</label>
          <textarea
            class="vd-textarea"
            id="ticket-description"
            formControlName="description"
            [maxLength]="descriptionMax"
            [attr.aria-invalid]="invalid('description')"
            [attr.aria-describedby]="invalid('description') ? 'ticket-description-error ticket-description-help' : 'ticket-description-help'"
          ></textarea>
          @if (invalid('description')) {
            <p class="vd-error-text" id="ticket-description-error">{{ messageFor('description') }}</p>
          }
          <div class="vd-help">
            <span id="ticket-description-help" i18n>What you expected, what happened instead, and since when.</span>
            <span class="vd-counter" aria-hidden="true">{{ descriptionLength() }}/{{ descriptionMax }}</span>
          </div>
        </div>

        @if (staff()) {
          <fieldset class="m-0 border-0 p-0">
            <legend class="vd-label p-0" i18n>Priority</legend>
            <div class="vd-segmented">
              @for (priority of priorities; track priority) {
                <label
                  class="relative inline-flex h-8 cursor-pointer items-center rounded-[6px] px-[14px] text-label font-medium text-muted has-checked:bg-surface has-checked:text-fg has-checked:shadow-[0_0_0_1px_var(--vd-border),0_1px_2px_rgb(12_13_18/0.06)] has-focus-visible:outline-2 has-focus-visible:outline-offset-1 has-focus-visible:outline-focus"
                >
                  <input class="pointer-events-none absolute opacity-0" type="radio" formControlName="priority" [value]="priority" [attr.value]="priority" />
                  {{ priorityLabels[priority] }}
                </label>
              }
            </div>
            <p class="vd-help" i18n>Requests from customers start as Medium. Only staff choose it.</p>
          </fieldset>
        }

        <div>
          <span class="vd-label" id="ticket-files-label" i18n>Files <small>(optional)</small></span>
          <vd-ticket-files [(files)]="files" labelledBy="ticket-files-label" />
        </div>

        <div class="flex gap-2">
          <button class="vd-action" type="submit" [disabled]="submitting()">
            @if (submitting()) {
              <span class="vd-spinner" aria-hidden="true"></span>
            }
            @if (staff()) {
              <ng-container i18n>Create ticket</ng-container>
            } @else {
              <ng-container i18n>Send request</ng-container>
            }
          </button>
          <a class="vd-action vd-action--ghost" routerLink=".." i18n>Cancel</a>
        </div>
      </form>
    </div>
  `,
})
export class NewTicketPage {
  protected readonly active = inject(ActiveOrganization);
  private readonly ticketsService = inject(TicketsService);
  private readonly router = inject(Router);
  private readonly document = inject(DOCUMENT);
  private readonly crumb = inject(ShellCrumb);
  private readonly titleService = inject(Title);

  protected readonly subjectMax = SUBJECT_MAX;
  protected readonly descriptionMax = DESCRIPTION_MAX;
  protected readonly priorities = PRIORITIES;
  protected readonly priorityLabels = PRIORITY_LABELS;

  protected readonly form = inject(FormBuilder).nonNullable.group({
    subject: ['', [Validators.required, Validators.maxLength(SUBJECT_MAX), notBlank]],
    description: ['', [Validators.required, Validators.maxLength(DESCRIPTION_MAX), notBlank]],
    priority: ['MEDIUM' as TicketPriority],
  });
  protected readonly files = signal<File[]>([]);
  protected readonly submitting = signal(false);
  protected readonly serverError = signal<string | null>(null);
  private readonly attempted = signal(false);
  private readonly values = signal(this.form.getRawValue());

  protected readonly staff = computed(() => this.active.capabilities()?.workTickets ?? false);
  protected readonly title = computed(() => {
    const organization = this.active.organization();
    return organization ? newTicketLabel(organization.role) : $localize`New ticket`;
  });
  protected readonly listLabel = computed(() => {
    const organization = this.active.organization();
    return organization ? ticketsLabel(organization.role) : $localize`Tickets`;
  });
  protected readonly subjectLength = computed(() => this.values().subject.length);
  protected readonly descriptionLength = computed(() => this.values().description.length);
  protected readonly errors = computed(() => {
    this.values();
    if (!this.attempted()) {
      return [];
    }
    return (['subject', 'description'] as const)
      .filter((field) => this.form.controls[field].invalid)
      .map((field) => ({ field: `ticket-${field}`, message: this.messageFor(field) }));
  });

  constructor() {
    this.form.valueChanges.subscribe(() => this.values.set(this.form.getRawValue()));
    effect(() => {
      const title = this.title();
      untracked(() => {
        this.crumb.set(title);
        this.titleService.setTitle(`${title} · VernuDesk`);
      });
    });
    inject(DestroyRef).onDestroy(() => this.crumb.set(null));
    setTimeout(() => this.document.querySelector<HTMLElement>('#ticket-subject')?.focus());
  }

  protected invalid(field: 'subject' | 'description'): boolean {
    this.values();
    return this.attempted() && this.form.controls[field].invalid;
  }

  protected messageFor(field: 'subject' | 'description'): string {
    if (field === 'subject') {
      return this.form.controls.subject.hasError('maxlength')
        ? $localize`Keep the subject under 200 characters.`
        : $localize`Enter a subject.`;
    }
    return this.form.controls.description.hasError('maxlength')
      ? $localize`Keep the description under 20,000 characters.`
      : $localize`Describe the problem.`;
  }

  private uploadErrorFor(error: unknown): string {
    if (statusOf(error) === 0) {
      return this.staff()
        ? $localize`The ticket was created, but the files couldn't be sent. Attach them to a reply.`
        : $localize`The request was created, but the files couldn't be sent. Attach them to a reply.`;
    }
    const reason = detailOf(error) ?? $localize`the server refused them.`;
    return this.staff()
      ? $localize`The ticket was created, but the files were not attached: ${reason}:reason: Attach them to a reply.`
      : $localize`The request was created, but the files were not attached: ${reason}:reason: Attach them to a reply.`;
  }

  /** Asks the browser to confirm leaving the page while the request is half written. */
  protected warnIfUnsaved(event: BeforeUnloadEvent): void {
    if (!this.submitting() && (this.form.dirty || this.files().length)) {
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
      setTimeout(() => this.document.querySelector<HTMLElement>('#new-ticket-errors')?.focus());
      return;
    }
    this.submitting.set(true);
    this.serverError.set(null);
    const { subject, description, priority } = this.form.getRawValue();
    try {
      const ticket = await this.ticketsService.create(organizationId, {
        subject: subject.trim(),
        description: description.trim(),
        ...(this.staff() ? { priority } : {}),
      });
      const state: CreatedTicketState = { notice: this.staff() ? $localize`Ticket created.` : $localize`Request created.` };
      if (this.files().length) {
        try {
          await this.ticketsService.upload(organizationId, ticket.id, this.files());
        } catch (error) {
          state.uploadError = this.uploadErrorFor(error);
        }
      }
      await this.router.navigate(['/o', organizationId, 'tickets', ticket.id], { state });
    } catch (error) {
      const status = statusOf(error);
      if (status === 400 || status === 403) {
        this.serverError.set(detailOf(error) ?? $localize`The ticket could not be created. Check the details and try again.`);
      } else if (status !== 401) {
        this.serverError.set(UNREACHABLE_MESSAGE);
      }
    } finally {
      this.submitting.set(false);
    }
  }
}

function notBlank(control: { value: string }): { blank: true } | null {
  return control.value && !control.value.trim() ? { blank: true } : null;
}
