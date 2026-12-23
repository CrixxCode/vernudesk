import { DOCUMENT, DatePipe, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { Router, RouterLink } from '@angular/router';

import { ActiveOrganization } from '../shell/active-organization';
import { knowledgeLabel } from '../shell/navigation';
import { ShellCrumb } from '../shell/shell-crumb';
import { Icon } from '../shared/icon';
import { SHORT_DATE_TIME } from '../shared/date-formats';
import { UNREACHABLE_MESSAGE, detailOf, statusOf } from '../shared/problem';
import { relativeTime } from '../shared/relative-time';
import { Select, SelectOption } from '../shared/select';
import { fileSize } from '../tickets/ticket-rules';
import { DocumentIndexingStatus, DocumentPublicationBadge, DocumentTypeIcon, DocumentVisibilityTag } from './knowledge-badges';
import {
  BODY_MAX,
  CreatedDocumentState,
  INDEXING,
  indexingFailureText,
  INDEXING_POLL_MS,
  LibraryArrivalState,
  TITLE_MAX,
  VISIBILITIES,
  VISIBILITY,
  checkPdf,
  isIndexing,
  notBlank,
  paragraphsOf,
} from './knowledge-rules';
import { DocumentChanges, DocumentDetails, DocumentVisibility, KnowledgeService } from './knowledge.service';

type LoadState = 'loading' | 'ready' | 'missing' | 'failed';
type Busy = 'publication' | 'visibility' | 'save' | 'file' | 'reindex' | 'delete' | null;

const NOTE_TIMEOUT_MS = 5000;

/**
 * One document of the library (VD-S3-07, disposition "Page"): its text or its PDF on the left and,
 * for those who manage the library, its settings on the right: publication, visibility, indexing
 * and deletion. "Edit" (articles) or "Rename" (PDF) turns the content into a form in place.
 *
 * Everything shown comes from the server, which authorizes each call: a document the account
 * can't read answers 404, the same as one that doesn't exist. A new title, text or file sends the
 * document to be indexed again; publishing or changing the visibility doesn't (VD-048). While it
 * is being indexed, the page reads it again every few seconds to show the progress.
 */
@Component({
  selector: 'vd-knowledge-document-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    DatePipe,
    DecimalPipe,
    ReactiveFormsModule,
    RouterLink,
    Icon,
    Select,
    DocumentTypeIcon,
    DocumentVisibilityTag,
    DocumentPublicationBadge,
    DocumentIndexingStatus,
  ],
  templateUrl: './knowledge-document.page.html',
  host: { '(document:keydown.escape)': 'cancelDelete()', '(window:beforeunload)': 'warnIfUnsaved($event)' },
})
export class KnowledgeDocumentPage {
  /** From the route. Never trusted: the server answers 404 for a document the account can't read. */
  readonly documentId = input.required<string>();

  protected readonly active = inject(ActiveOrganization);
  private readonly knowledge = inject(KnowledgeService);
  private readonly router = inject(Router);
  private readonly document = inject(DOCUMENT);
  private readonly crumb = inject(ShellCrumb);
  private readonly titleService = inject(Title);

  protected readonly item = signal<DocumentDetails | null>(null);
  protected readonly state = signal<LoadState>('loading');
  protected readonly busy = signal<Busy>(null);
  protected readonly editing = signal(false);
  protected readonly confirmingDelete = signal(false);
  protected readonly note = signal<string | null>(null);
  protected readonly actionError = signal<string | null>(null);
  private readonly attempted = signal(false);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    title: ['', [Validators.required, Validators.maxLength(TITLE_MAX), notBlank]],
    body: ['', [Validators.maxLength(BODY_MAX)]],
  });
  private readonly values = signal(this.form.getRawValue());

  protected readonly manager = computed(() => this.active.capabilities()?.manageKnowledge ?? false);
  protected readonly readsInternal = computed(() => this.active.capabilities()?.readInternalKnowledge ?? false);
  protected readonly libraryLabel = computed(() => {
    const organization = this.active.organization();
    return organization ? knowledgeLabel(organization.role) : $localize`Knowledge`;
  });
  protected readonly paragraphs = computed(() => paragraphsOf(this.item()?.body ?? null));
  protected readonly isPdf = computed(() => this.item()?.type === 'PDF');
  protected readonly published = computed(() => this.item()?.publicationStatus === 'PUBLISHED');
  /** Who reads it once published, under the publication button. */
  protected readonly publicationHelp = computed(() => {
    const item = this.item();
    if (!item) {
      return '';
    }
    if (item.publicationStatus === 'DRAFT') {
      return $localize`Only owners and administrators see drafts. The assistant never uses them.`;
    }
    return item.visibility === 'SHARED_WITH_CUSTOMERS' ? $localize`Visible to staff and customers.` : $localize`Visible to staff.`;
  });
  protected readonly visibilityOptions: readonly SelectOption[] = VISIBILITIES.map((visibility) => ({
    value: visibility,
    label: VISIBILITY[visibility].long,
    hint: VISIBILITY[visibility].help,
  }));
  protected readonly titleInvalid = computed(() => {
    this.values();
    return this.attempted() && this.form.controls.title.invalid;
  });
  protected readonly bodyInvalid = computed(() => {
    this.values();
    return this.attempted() && !this.isPdf() && (this.form.controls.body.invalid || !this.values().body.trim());
  });
  protected readonly titleLength = computed(() => this.values().title.length);
  protected readonly bodyLength = computed(() => this.values().body.length);

  protected readonly indexing = INDEXING;
  protected readonly indexingFailureText = indexingFailureText;
  protected readonly shortDateTime = SHORT_DATE_TIME;
  protected readonly formerMember = $localize`Former member`;
  protected readonly titleMax = TITLE_MAX;
  protected readonly bodyMax = BODY_MAX;
  protected readonly fileSize = fileSize;
  protected readonly relativeTime = relativeTime;
  protected readonly visibility = VISIBILITY;
  protected readonly unreachable = UNREACHABLE_MESSAGE;

  private loads = 0;
  private noteTimer: ReturnType<typeof setTimeout> | undefined;
  private pollTimer: ReturnType<typeof setTimeout> | undefined;
  private readonly arrival = (this.document.defaultView?.history.state ?? {}) as CreatedDocumentState;

  constructor() {
    this.form.valueChanges.subscribe(() => this.values.set(this.form.getRawValue()));
    effect(() => {
      const organizationId = this.active.organization()?.id;
      const documentId = this.documentId();
      if (organizationId) {
        untracked(() => void this.load(organizationId, documentId));
      }
    });
    inject(DestroyRef).onDestroy(() => {
      clearTimeout(this.noteTimer);
      clearTimeout(this.pollTimer);
      this.crumb.set(null);
    });
  }

  protected fileUrl(): string {
    return this.knowledge.fileUrl(this.active.organization()?.id ?? '', this.documentId());
  }

  // ---- Publication and visibility: they never send the document back to be indexed ----

  protected async togglePublication(): Promise<void> {
    const item = this.item();
    if (!item) {
      return;
    }
    const publishing = item.publicationStatus === 'DRAFT';
    await this.change(
      'publication',
      { publicationStatus: publishing ? 'PUBLISHED' : 'DRAFT' },
      publishing ? $localize`Published.` : $localize`Moved to drafts. Only owners and administrators see it now.`,
    );
    this.focus('#doc-publication-toggle');
  }

  protected async changeVisibility(value: string): Promise<void> {
    const visibility = value as DocumentVisibility;
    await this.change('visibility', { visibility }, $localize`Visibility changed to ${VISIBILITY[visibility].long}:visibility:.`);
  }

  // ---- Title, text and file: they send it back to be indexed (VD-048) ----

  protected startEditing(): void {
    const item = this.item();
    if (!item) {
      return;
    }
    this.form.reset({ title: item.title, body: item.body ?? '' });
    this.values.set(this.form.getRawValue());
    this.attempted.set(false);
    this.actionError.set(null);
    this.confirmingDelete.set(false);
    this.editing.set(true);
    this.focus('#doc-edit-title');
  }

  /** Asks the browser to confirm leaving the page with changes to the title or text not saved. */
  protected warnIfUnsaved(event: BeforeUnloadEvent): void {
    if (this.editing() && this.form.dirty && this.busy() !== 'save') {
      event.preventDefault();
    }
  }

  protected cancelEditing(): void {
    this.editing.set(false);
    this.focus('#doc-edit');
  }

  protected async save(): Promise<void> {
    const item = this.item();
    this.attempted.set(true);
    this.values.set(this.form.getRawValue());
    if (!item || this.titleInvalid() || this.bodyInvalid()) {
      this.focus(this.titleInvalid() ? '#doc-edit-title' : '#doc-edit-body');
      return;
    }
    const title = this.values().title.trim();
    const body = item.type === 'ARTICLE' ? this.values().body.trim() : null;
    if (title === item.title && body === item.body) {
      this.cancelEditing();
      return;
    }
    const saved = await this.change('save', { title, body }, $localize`Changes saved. The document will be indexed again.`);
    if (saved) {
      this.editing.set(false);
      this.focus('#doc-title');
    }
  }

  protected async replaceFile(input: HTMLInputElement): Promise<void> {
    const chosen = input.files?.[0];
    input.value = '';
    const { file, error } = checkPdf(chosen);
    if (error) {
      this.actionError.set(error);
      return;
    }
    if (file) {
      await this.run('file', (organizationId, documentId) => this.knowledge.replaceFile(organizationId, documentId, file), $localize`File replaced. The document will be indexed again.`);
    }
  }

  protected async reindex(): Promise<void> {
    await this.run(
      'reindex',
      async (organizationId, documentId) => {
        await this.knowledge.reindex(organizationId, documentId);
        return this.knowledge.get(organizationId, documentId);
      },
      $localize`The document will be indexed again.`,
    );
  }

  // ---- Deletion ----

  protected askDelete(): void {
    this.confirmingDelete.set(true);
    this.focus('#doc-delete-confirm');
  }

  protected cancelDelete(): void {
    if (this.confirmingDelete()) {
      this.confirmingDelete.set(false);
      this.focus('#doc-delete');
    }
  }

  protected async remove(): Promise<void> {
    const organizationId = this.active.organization()?.id;
    const item = this.item();
    if (!organizationId || !item || this.busy()) {
      return;
    }
    this.busy.set('delete');
    this.actionError.set(null);
    try {
      await this.knowledge.delete(organizationId, item.id);
      const state: LibraryArrivalState = { notice: $localize`“${item.title}:title:” was deleted.` };
      await this.router.navigate(['/o', organizationId, 'knowledge'], { state });
    } catch (error) {
      this.handleActionError(error, organizationId, item.id);
    } finally {
      this.busy.set(null);
    }
  }

  // ---- Loading ----

  protected reload(): void {
    const organizationId = this.active.organization()?.id;
    if (organizationId) {
      void this.load(organizationId, this.documentId());
    }
  }

  private async load(organizationId: string, documentId: string): Promise<void> {
    const load = ++this.loads;
    clearTimeout(this.pollTimer);
    this.state.set('loading');
    this.item.set(null);
    this.crumb.set(null);
    this.editing.set(false);
    this.confirmingDelete.set(false);
    try {
      const item = await this.knowledge.get(organizationId, documentId);
      if (load !== this.loads) {
        return;
      }
      this.show(item);
      this.state.set('ready');
      if (this.arrival.notice) {
        this.showNote(this.arrival.notice);
        this.arrival.notice = undefined;
      }
      this.focus('#doc-title');
    } catch (error) {
      if (load !== this.loads) {
        return;
      }
      const status = statusOf(error);
      if (status === 404 || status === 400) {
        this.state.set('missing');
        this.titleService.setTitle($localize`Document not found · VernuDesk`);
        this.focus('#doc-title');
      } else if (status !== 401) {
        this.state.set('failed');
      }
    }
  }

  /** Shows a version of the document and, while it is being indexed, asks for it again later. */
  private show(item: DocumentDetails): void {
    this.item.set(item);
    this.crumb.set(item.title);
    this.titleService.setTitle(`${item.title} · VernuDesk`);
    clearTimeout(this.pollTimer);
    if (this.manager() && isIndexing(item.indexingStatus)) {
      const load = this.loads;
      this.pollTimer = setTimeout(() => void this.poll(item.id, load), INDEXING_POLL_MS);
    }
  }

  private async poll(documentId: string, load: number): Promise<void> {
    const organizationId = this.active.organization()?.id;
    if (!organizationId || load !== this.loads) {
      return;
    }
    try {
      const item = await this.knowledge.get(organizationId, documentId);
      if (load === this.loads) {
        this.show(item);
      }
    } catch {
      if (load === this.loads) {
        // Keep what is on screen and try again later.
        this.pollTimer = setTimeout(() => void this.poll(documentId, load), INDEXING_POLL_MS * 2);
      }
    }
  }

  /** The server replaces every field at once: the current values, with these changes. */
  private change(busy: Exclude<Busy, null>, changes: Partial<DocumentChanges>, success: string): Promise<boolean> {
    return this.run(
      busy,
      (organizationId, documentId) => {
        const item = this.item()!;
        return this.knowledge.update(organizationId, documentId, {
          title: item.title,
          body: item.type === 'ARTICLE' ? item.body : null,
          visibility: item.visibility,
          publicationStatus: item.publicationStatus,
          ...changes,
        });
      },
      success,
    );
  }

  private async run(
    busy: Exclude<Busy, null>,
    call: (organizationId: string, documentId: string) => Promise<DocumentDetails>,
    success: string,
  ): Promise<boolean> {
    const organizationId = this.active.organization()?.id;
    const item = this.item();
    if (!organizationId || !item || this.busy()) {
      return false;
    }
    this.busy.set(busy);
    this.actionError.set(null);
    try {
      this.show(await call(organizationId, item.id));
      this.showNote(success);
      return true;
    } catch (error) {
      this.handleActionError(error, organizationId, item.id);
      return false;
    } finally {
      this.busy.set(null);
    }
  }

  private handleActionError(error: unknown, organizationId: string, documentId: string): void {
    const status = statusOf(error);
    if (status === 401) {
      return;
    }
    if (status === 404) {
      this.state.set('missing');
      this.crumb.set(null);
      return;
    }
    if (status === 400 || status === 403 || status === 409 || status === 413) {
      this.actionError.set(detailOf(error) ?? $localize`That change is not allowed right now.`);
      // Someone else may have changed the document: show its current state.
      void this.refresh(organizationId, documentId);
    } else {
      this.actionError.set(UNREACHABLE_MESSAGE);
    }
  }

  private async refresh(organizationId: string, documentId: string): Promise<void> {
    try {
      this.show(await this.knowledge.get(organizationId, documentId));
    } catch {
      // The page keeps what it has; the next action reads it again.
    }
  }

  private showNote(message: string): void {
    clearTimeout(this.noteTimer);
    this.note.set(message);
    this.noteTimer = setTimeout(() => this.note.set(null), NOTE_TIMEOUT_MS);
  }

  /** The first element that matches, after the view updates. */
  private focus(selectors: string): void {
    setTimeout(() => {
      for (const selector of selectors.split(',')) {
        const element = this.document.querySelector<HTMLElement>(selector.trim());
        if (element) {
          element.focus({ preventScroll: selector.trim() === '#doc-title' });
          return;
        }
      }
    });
  }
}
