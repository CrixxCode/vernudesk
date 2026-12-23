import { DOCUMENT, DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  computed,
  effect,
  inject,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { ActiveOrganization } from '../shell/active-organization';
import { knowledgeLabel } from '../shell/navigation';
import { Icon } from '../shared/icon';
import { UNREACHABLE_MESSAGE, statusOf } from '../shared/problem';
import { relativeTime } from '../shared/relative-time';
import { DocumentIndexingStatus, DocumentPublicationBadge, DocumentTypeIcon, DocumentVisibilityTag } from './knowledge-badges';
import {
  INDEXING_POLL_MS,
  LIBRARY_FILTERS,
  LibraryArrivalState,
  LibraryFilter,
  isIndexing,
  isLibraryFilter,
  matchesTitle,
  typeLine,
} from './knowledge-rules';
import { DocumentSummary, KnowledgeService } from './knowledge.service';

type LoadState = 'loading' | 'ready' | 'failed';

const NOTE_TIMEOUT_MS = 5000;
const EMPTY_FILTER_TEXT: Record<Exclude<LibraryFilter, 'all'>, [string, string]> = {
  published: [
    $localize`Nothing published yet`,
    $localize`Publish a draft to let your team, and customers if it is shared, read it.`,
  ],
  drafts: [$localize`No drafts`, $localize`New articles and PDF files start here.`],
  attention: [$localize`Nothing needs attention`, $localize`Documents that could not be indexed appear here.`],
};

/**
 * The knowledge library (VD-S3-07, disposition "Page" in docs/design/knowledge/direction-approved.md).
 * The server decides which documents come back: the whole library, drafts included, for those
 * who manage it (`knowledge:manage`), published documents for the staff and only the shared ones
 * for a customer. This page chooses the columns and filters by title in the browser, since the API
 * returns the whole library. While a document is waiting to be indexed or being indexed, the list
 * is read again every few seconds so the progress shows.
 */
@Component({
  selector: 'vd-knowledge-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, RouterLink, Icon, DocumentTypeIcon, DocumentVisibilityTag, DocumentPublicationBadge, DocumentIndexingStatus],
  host: { '(document:keydown)': 'onKeydown($event)' },
  template: `
    <div class="vd-page">
      <header class="vd-page-head">
        <div>
          <h1 id="vd-page-title" tabindex="-1">
            {{ title() }}
            @if (documents(); as all) {
              <span class="vd-count"
                >{{ all.length }}<span class="vd-visually-hidden" i18n> {all.length, plural, =1 {document} other {documents}}</span></span
              >
            }
          </h1>
          <p>{{ intro() }}</p>
        </div>
      </header>

      <div class="not-empty:mb-4" aria-live="polite">
        @if (note(); as message) {
          <div class="vd-success-note" role="status">
            <vd-icon name="circle-check" [size]="18" />
            <span>{{ message }}</span>
          </div>
        }
      </div>

      @if (state() !== 'failed' && (documents()?.length ?? 1) > 0) {
        <div class="mb-3 flex flex-wrap items-center gap-2" role="search" aria-label="Filter documents" i18n-aria-label>
          @if (manager()) {
            <div class="vd-segmented vd-segmented--scroll max-w-full" role="group" aria-label="Show" i18n-aria-label="Group of filters that choose which documents to show">
              @for (option of filters; track option.value) {
                <button type="button" [attr.aria-pressed]="filter() === option.value" (click)="changeFilter(option.value)">
                  {{ option.label }}
                  @if (counts(); as count) {
                    <span class="vd-filter-count">{{ count[option.value] }}</span>
                  }
                </button>
              }
            </div>
          }
          <label class="relative flex max-w-[320px] min-w-0 flex-[1_1_240px] items-center max-md:max-w-none max-md:basis-full">
            <span class="vd-visually-hidden" i18n>Search by title</span>
            <vd-icon class="pointer-events-none absolute left-2.5 flex text-muted" name="search" [size]="16" />
            <input
              #search
              id="knowledge-search"
              name="q"
              class="vd-input h-9 border-line pr-9 pl-[34px] text-label hover:border-line-control [&::-webkit-search-cancel-button]:hidden"
              type="search"
              placeholder="Search by title…"
              i18n-placeholder
              autocomplete="off"
              spellcheck="false"
              aria-keyshortcuts="/"
              maxlength="200"
              [value]="searchText()"
              (input)="onSearch(search.value)"
              (keydown.escape)="clearSearch($event)"
            />
            @if (searchText()) {
              <button class="vd-icon-button absolute right-1 size-7" type="button" aria-label="Clear search" i18n-aria-label (click)="clearSearch()">
                <vd-icon name="x" [size]="14" />
              </button>
            } @else {
              <kbd class="vd-kbd pointer-events-none absolute right-2.5 max-md:hidden" aria-hidden="true">/</kbd>
            }
          </label>
        </div>
      }

      <p class="vd-visually-hidden" role="status">{{ announcement() }}</p>

      @switch (state()) {
        @case ('ready') {
          @if (shown().length) {
            <div class="vd-table-wrap">
              <table class="vd-table">
                <caption class="vd-visually-hidden" i18n>
                  {{ title() }} of {{ active.organization()?.name }}
                </caption>
                <thead>
                  <tr>
                    <th scope="col" i18n>Title</th>
                    @if (readsInternal()) {
                      <th scope="col" [class]="wideColumn()" i18n>Visibility</th>
                    }
                    @if (manager()) {
                      <th scope="col" i18n>Status</th>
                      <th scope="col" class="max-md:hidden" i18n="Column of the indexing status">Indexing</th>
                    }
                    <th scope="col" [class]="wideColumn()" i18n>Updated</th>
                  </tr>
                </thead>
                <tbody>
                  @for (document of shown(); track document.id) {
                    <tr class="vd-row-link" (click)="open(document, $event)">
                      <td class="min-w-[260px] max-md:min-w-0">
                        <span class="vd-doc-title">
                          <vd-doc-icon [type]="document.type" />
                          <span class="min-w-0">
                            <a class="vd-row-link__title wrap-anywhere" [routerLink]="[document.id]">{{ document.title }}</a>
                            <small>{{ typeLine(document) }}</small>
                          </span>
                        </span>
                      </td>
                      @if (readsInternal()) {
                        <td [class]="wideColumn()"><vd-doc-visibility [visibility]="document.visibility" /></td>
                      }
                      @if (manager()) {
                        <td><vd-doc-publication [status]="document.publicationStatus" /></td>
                        <td class="max-md:hidden">
                          @if (document.indexingStatus; as indexing) {
                            <vd-doc-indexing [status]="indexing" />
                          }
                        </td>
                      }
                      <td class="vd-muted" [class]="wideColumn()">
                        <time [attr.datetime]="document.updatedAt" [title]="document.updatedAt | date: 'medium'">{{
                          relativeTime(document.updatedAt)
                        }}</time>
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          } @else if (searchText().trim()) {
            <div class="vd-empty">
              <span class="vd-empty__icon"><vd-icon name="search" [size]="22" /></span>
              <h2 i18n>No documents match</h2>
              <p>
                @if (filter() === 'all') {
                  <ng-container i18n>Nothing with “{{ searchText().trim() }}” in its title.</ng-container>
                } @else {
                  <ng-container i18n>Nothing with “{{ searchText().trim() }}” in its title among these documents.</ng-container>
                }
              </p>
              <div class="vd-empty__actions">
                <button class="vd-action vd-action--secondary" type="button" (click)="clearSearch()" i18n>Clear search</button>
              </div>
            </div>
          } @else if (manager() && filter() !== 'all' && (documents()?.length ?? 0) > 0) {
            <div class="vd-empty">
              <span class="vd-empty__icon"><vd-icon name="book" [size]="22" /></span>
              <h2>{{ emptyFilterText()[0] }}</h2>
              <p>{{ emptyFilterText()[1] }}</p>
              <div class="vd-empty__actions">
                <button class="vd-action vd-action--secondary" type="button" (click)="changeFilter('all')" i18n>Show all documents</button>
              </div>
            </div>
          } @else {
            <div class="vd-empty">
              <span class="vd-empty__icon"><vd-icon name="book" [size]="22" /></span>
              @if (manager()) {
                <h2 i18n>Your library is empty</h2>
                <p i18n>Write an article or upload a PDF. Both start as drafts, visible only to owners and administrators.</p>
                <div class="vd-empty__actions">
                  <a class="vd-action" routerLink="new"><vd-icon name="plus" [size]="16" /><ng-container i18n>New article</ng-container></a>
                  <a class="vd-action vd-action--secondary" routerLink="upload"
                    ><vd-icon name="upload" [size]="16" /><ng-container i18n>Upload PDF</ng-container></a
                  >
                </div>
              } @else if (readsInternal()) {
                <h2 i18n>Nothing published yet</h2>
                <p i18n>Articles and PDF files appear here once an owner or administrator publishes them.</p>
              } @else {
                <h2 i18n>No help articles yet</h2>
                <p i18n>Articles your support team shares with you will appear here.</p>
              }
            </div>
          }
        }
        @case ('failed') {
          <div class="vd-alert" role="alert">
            <vd-icon name="alert" [size]="18" />
            <span>{{ unreachable }}</span>
          </div>
          <div class="retry mt-3">
            <button class="vd-action vd-action--secondary" type="button" (click)="reload()">
              <vd-icon name="refresh" [size]="16" />
              <ng-container i18n>Try again</ng-container>
            </button>
          </div>
        }
        @default {
          <div class="vd-table-wrap" aria-busy="true">
            <p class="vd-visually-hidden" role="status" i18n>Loading the library…</p>
            <table class="vd-table" aria-hidden="true">
              <tbody>
                @for (width of placeholders; track $index) {
                  <tr>
                    <td>
                      <span class="vd-doc-title">
                        <span class="vd-skeleton size-7 rounded-[7px]"></span>
                        <span class="vd-skeleton" [style.width.px]="width"></span>
                      </span>
                    </td>
                    <td class="max-md:hidden"><span class="vd-skeleton w-[72px]"></span></td>
                    <td class="max-md:hidden"><span class="vd-skeleton w-[56px]"></span></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        }
      }
    </div>
  `,
})
export class KnowledgePage {
  protected readonly active = inject(ActiveOrganization);
  private readonly knowledge = inject(KnowledgeService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly titleService = inject(Title);
  private readonly document = inject(DOCUMENT);
  private readonly searchInput = viewChild<ElementRef<HTMLInputElement>>('search');

  protected readonly manager = computed(() => this.active.capabilities()?.manageKnowledge ?? false);
  protected readonly readsInternal = computed(() => this.active.capabilities()?.readInternalKnowledge ?? false);
  protected readonly title = computed(() => {
    const organization = this.active.organization();
    return organization ? knowledgeLabel(organization.role) : $localize`Knowledge`;
  });
  /**
   * Columns that leave the table first when it narrows: on phones for everyone, and on tablets and small laptops too
   * for those who manage the library, whose table has five columns.
   */
  protected readonly wideColumn = computed(() => (this.manager() ? 'max-xl:hidden' : 'max-md:hidden'));
  protected readonly intro = computed(() => {
    const name = this.active.organization()?.name ?? '';
    if (this.manager()) {
      return $localize`Articles and PDF files of ${name}:organization:. Drafts are only visible to owners and administrators.`;
    }
    return this.readsInternal()
      ? $localize`What ${name}:organization: has published for its team and customers.`
      : $localize`Answers ${name}:organization: shares with you.`;
  });

  protected readonly documents = signal<DocumentSummary[] | null>(null);
  protected readonly state = signal<LoadState>('loading');
  protected readonly note = signal<string | null>(null);
  protected readonly announcement = signal('');
  protected readonly filter = signal<LibraryFilter>(this.initialFilter());
  protected readonly searchText = signal(this.route.snapshot.queryParamMap.get('q') ?? '');

  /** "All 7, Published 4, Drafts 3, Needs attention 1", for the filter buttons. */
  protected readonly counts = computed(() => {
    const all = this.documents();
    if (!all) {
      return null;
    }
    return Object.fromEntries(LIBRARY_FILTERS.map((option) => [option.value, all.filter(option.matches).length])) as Record<
      LibraryFilter,
      number
    >;
  });
  protected readonly shown = computed(() => {
    const all = this.documents() ?? [];
    const filter = this.manager() ? LIBRARY_FILTERS.find((option) => option.value === this.filter()) : undefined;
    const search = this.searchText();
    return all.filter((document) => (!filter || filter.matches(document)) && matchesTitle(document, search));
  });
  protected readonly emptyFilterText = computed(() => {
    const filter = this.filter();
    return filter === 'all' ? ['', ''] : EMPTY_FILTER_TEXT[filter];
  });

  protected readonly filters = LIBRARY_FILTERS;
  protected readonly typeLine = typeLine;
  protected readonly relativeTime = relativeTime;
  protected readonly unreachable = UNREACHABLE_MESSAGE;
  protected readonly placeholders = [240, 190, 280, 170, 220];

  private loads = 0;
  private pollTimer: ReturnType<typeof setTimeout> | undefined;
  private noteTimer: ReturnType<typeof setTimeout> | undefined;
  private urlTimer: ReturnType<typeof setTimeout> | undefined;
  private readonly arrival = (this.document.defaultView?.history.state ?? {}) as LibraryArrivalState;

  constructor() {
    effect(() => {
      const title = this.title();
      untracked(() => this.titleService.setTitle(`${title} · VernuDesk`));
    });
    effect(() => {
      const organizationId = this.active.organization()?.id;
      if (organizationId) {
        untracked(() => void this.load(organizationId, false));
      }
    });
    // Say how many documents the search or filter leaves, once the list is there.
    effect(() => {
      const count = this.shown().length;
      const narrowed = !!this.searchText().trim() || (this.manager() && this.filter() !== 'all');
      untracked(() => {
        if (this.state() === 'ready' && narrowed) {
          this.announcement.set(
            count === 0 ? $localize`No documents match` : count === 1 ? $localize`1 document` : $localize`${count}:count: documents`,
          );
        }
      });
    });
    if (this.arrival.notice) {
      this.showNote(this.arrival.notice);
      this.arrival.notice = undefined;
    }
    inject(DestroyRef).onDestroy(() => {
      clearTimeout(this.pollTimer);
      clearTimeout(this.noteTimer);
      clearTimeout(this.urlTimer);
    });
  }

  protected changeFilter(filter: LibraryFilter): void {
    this.filter.set(filter);
    this.updateAddress();
  }

  protected onSearch(value: string): void {
    this.searchText.set(value);
    clearTimeout(this.urlTimer);
    this.urlTimer = setTimeout(() => this.updateAddress(), 300);
  }

  protected clearSearch(event?: Event): void {
    if (event && !this.searchText()) {
      return;
    }
    // Escape with text clears the search and goes no further (the shell would close its panels).
    event?.preventDefault();
    event?.stopPropagation();
    clearTimeout(this.urlTimer);
    this.searchText.set('');
    this.updateAddress();
    this.searchInput()?.nativeElement.focus();
  }

  /** "/" puts the focus in the search, unless the person is already typing somewhere. */
  protected onKeydown(event: KeyboardEvent): void {
    const target = event.target as HTMLElement | null;
    const typing = !!target && (/^(INPUT|TEXTAREA|SELECT)$/.test(target.tagName) || target.isContentEditable);
    if (event.key === '/' && !typing && !event.metaKey && !event.ctrlKey && !event.altKey && this.searchInput()) {
      event.preventDefault();
      this.searchInput()?.nativeElement.focus();
    }
  }

  /** The whole row opens the document; a click on the title link is left to the link. */
  protected open(document: DocumentSummary, event: MouseEvent): void {
    if ((event.target as Element | null)?.closest('a, button')) {
      return;
    }
    void this.router.navigate(['/o', this.active.organization()?.id, 'knowledge', document.id]);
  }

  protected reload(): void {
    const organizationId = this.active.organization()?.id;
    if (organizationId) {
      void this.load(organizationId, false);
    }
  }

  /** The filter and the search live in the address, so going back to the library keeps them. */
  private updateAddress(): void {
    const filter = this.filter();
    const q = this.searchText().trim();
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { filter: this.manager() && filter !== 'all' ? filter : null, q: q || null },
      replaceUrl: true,
    });
  }

  private initialFilter(): LibraryFilter {
    const filter = this.route.snapshot.queryParamMap.get('filter');
    return isLibraryFilter(filter) ? filter : 'all';
  }

  /** `quiet`: a refresh while indexing, which keeps the table on screen and errors to itself. */
  private async load(organizationId: string, quiet: boolean): Promise<void> {
    const load = ++this.loads;
    clearTimeout(this.pollTimer);
    if (!quiet) {
      this.state.set('loading');
      this.documents.set(null);
    }
    try {
      const documents = await this.knowledge.list(organizationId);
      if (load !== this.loads) {
        return;
      }
      this.documents.set(documents);
      this.state.set('ready');
      if (this.manager() && documents.some((document) => isIndexing(document.indexingStatus))) {
        this.pollTimer = setTimeout(() => void this.load(organizationId, true), INDEXING_POLL_MS);
      }
    } catch (error) {
      if (load !== this.loads || statusOf(error) === 401) {
        return;
      }
      if (quiet) {
        // Keep what is on screen and try again later.
        this.pollTimer = setTimeout(() => void this.load(organizationId, true), INDEXING_POLL_MS * 2);
      } else {
        this.state.set('failed');
      }
    }
  }

  private showNote(message: string): void {
    clearTimeout(this.noteTimer);
    this.note.set(message);
    this.noteTimer = setTimeout(() => this.note.set(null), NOTE_TIMEOUT_MS);
  }
}
