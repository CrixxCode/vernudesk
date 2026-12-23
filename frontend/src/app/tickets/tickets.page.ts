import { DatePipe } from '@angular/common';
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
import { toSignal } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, Params, Router, RouterLink } from '@angular/router';
import { map } from 'rxjs';

import { activeLocale } from '../i18n/language';
import { ActiveOrganization } from '../shell/active-organization';
import { avatarToneOf, initialsOf, newTicketLabel, ticketsLabel } from '../shell/navigation';
import { Icon } from '../shared/icon';
import { UNREACHABLE_MESSAGE, statusOf } from '../shared/problem';
import { relativeTime } from '../shared/relative-time';
import { Select } from '../shared/select';
import { TicketPriorityLabel, TicketStatusBadge } from './ticket-badges';
import {
  ASSIGNEE_FILTER_OPTIONS,
  MAX_SEARCH_LENGTH,
  STATUS_FILTER_OPTIONS,
  TicketListFilters,
  apiQueryOf,
  defaultFilters,
  filtersFrom,
  isDefault,
  matchIn,
  queryParamsOf,
  sameFilters,
} from './ticket-list-filters';
import {
  TicketAssigneeFilter,
  TicketPage,
  TicketStatusFilter,
  TicketSummary,
  TicketsService,
} from './tickets.service';

type LoadState = 'loading' | 'ready' | 'failed';

const SEARCH_DELAY_MS = 250;

/**
 * The ticket list: the Inbox for the staff, with every ticket of the organization, and
 * "My requests" for a customer, with only their own (VD-S2-06). The server decides which tickets
 * come back (`tickets:read_all` or `tickets:read_own`); this page chooses the columns.
 *
 * VD-S2-07 (direction A, docs/design/tickets/filters/): a toolbar with a subject search and the
 * Status and Assignee selects, and pages of 25 with the total. The filters live in the address.
 * The staff start on open tickets; a customer on all their requests and never filters by assignee.
 * While a new page loads the current one stays, dimmed, so the table does not jump.
 */
@Component({
  selector: 'vd-tickets-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, RouterLink, Icon, Select, TicketStatusBadge, TicketPriorityLabel],
  host: { '(document:keydown)': 'onKeydown($event)' },
  template: `
    <div class="vd-page">
      <header class="vd-page-head">
        <div>
          <h1 id="vd-page-title" tabindex="-1">
            {{ title() }}
            @if (result(); as page) {
              <span class="vd-count"
                >{{ page.totalItems
                }}<span class="vd-visually-hidden" i18n>
                  {page.totalItems, plural, =1 {ticket} other {tickets}}</span
                ></span
              >
            }
          </h1>
          <p>
            @if (staff()) {
              <ng-container i18n>Requests from {{ active.organization()?.name }}, most recent first.</ng-container>
            } @else {
              <ng-container i18n>Requests you opened with {{ active.organization()?.name }}.</ng-container>
            }
          </p>
        </div>
      </header>

      <div class="mb-3 flex flex-wrap items-center gap-2" role="search" aria-label="Filter tickets" i18n-aria-label>
        <label
          class="relative flex max-w-[360px] min-w-0 flex-[1_1_260px] items-center max-md:max-w-none max-md:basis-full"
        >
          <span class="vd-visually-hidden" i18n>Search by subject</span>
          <vd-icon
            class="pointer-events-none absolute left-2.5 flex text-muted"
            name="search"
            [size]="16"
          />
          <input
            #search
            id="ticket-search"
            name="q"
            class="vd-input h-9 border-line pr-9 pl-[34px] text-label hover:border-line-control [&::-webkit-search-cancel-button]:hidden"
            type="search"
            placeholder="Search by subject…"
            i18n-placeholder
            autocomplete="off"
            spellcheck="false"
            aria-keyshortcuts="/"
            [attr.maxlength]="maxSearch"
            [value]="searchText()"
            (input)="onSearch(search.value)"
            (keydown.escape)="clearSearch($event)"
          />
          @if (searchText()) {
            <button
              class="vd-icon-button absolute right-1 size-7"
              type="button"
              aria-label="Clear search"
              i18n-aria-label
              (click)="clearSearch()"
            >
              <vd-icon name="x" [size]="14" />
            </button>
          } @else {
            <kbd
              class="vd-kbd pointer-events-none absolute right-2.5 max-md:hidden"
              aria-hidden="true"
              >/</kbd
            >
          }
        </label>
        <vd-select
          inputId="ticket-status-filter"
          name="Status"
          i18n-name
          [options]="statusOptions"
          [value]="filters().status"
          [defaultValue]="defaults().status"
          (changed)="changeStatus($event)"
        />
        @if (staff()) {
          <vd-select
            inputId="ticket-assignee-filter"
            name="Assignee"
            i18n-name
            [options]="assigneeOptions"
            [value]="filters().assignee"
            defaultValue="ANYONE"
            (changed)="changeAssignee($event)"
          />
        }
        @if (!unfiltered()) {
          <button
            class="vd-action vd-action--ghost text-accent"
            type="button"
            (click)="clearFilters()"
            i18n
          >
            Clear filters
          </button>
        }
      </div>

      <p class="vd-visually-hidden" role="status">{{ announcement() }}</p>

      @switch (state()) {
        @case ('ready') {
          @if (result(); as page) {
            @if (page.items.length) {
              <div
                class="vd-table-wrap transition-opacity duration-150 aria-busy:opacity-55"
                [attr.aria-busy]="refreshing() || null"
              >
                <table class="vd-table">
                  <caption class="vd-visually-hidden" i18n>
                    {{ title() }} of {{ active.organization()?.name }}
                  </caption>
                  <thead>
                    <tr>
                      <th scope="col" i18n>Subject</th>
                      @if (staff()) {
                        <th scope="col" class="max-md:hidden" i18n>Requester</th>
                      }
                      <th scope="col" i18n>Status</th>
                      @if (staff()) {
                        <th scope="col" class="max-md:hidden" i18n>Priority</th>
                        <th scope="col" class="max-md:hidden" i18n>Assignee</th>
                      }
                      <th scope="col" class="max-md:hidden" i18n>Updated</th>
                    </tr>
                  </thead>
                  <tbody>
                    @for (ticket of page.items; track ticket.id) {
                      <tr class="vd-row-link" (click)="open(ticket, $event)">
                        <td class="min-w-[240px] max-md:min-w-0">
                          <a class="vd-row-link__title" [routerLink]="[ticket.id]">
                            @if (matchOf(ticket.subject); as parts) {
                              {{ parts[0]
                              }}<mark class="rounded-[2px] bg-warning/25 text-inherit">{{
                                parts[1]
                              }}</mark
                              >{{ parts[2] }}
                            } @else {
                              {{ ticket.subject }}
                            }
                          </a>
                        </td>
                        @if (staff()) {
                          <td class="max-md:hidden">
                            <span class="vd-person">
                              <span
                                class="vd-avatar"
                                [attr.data-tone]="avatarToneOf(ticket.requesterName)"
                                aria-hidden="true"
                                >{{ initialsOf(ticket.requesterName) }}</span
                              >
                              <span translate="no">{{ ticket.requesterName }}</span>
                            </span>
                          </td>
                        }
                        <td><vd-ticket-status [status]="ticket.status" /></td>
                        @if (staff()) {
                          <td class="max-md:hidden">
                            <vd-ticket-priority [priority]="ticket.priority" />
                          </td>
                          <td class="max-md:hidden">
                            @if (ticket.assigneeName; as assignee) {
                              <span class="vd-person">
                                <span
                                  class="vd-avatar"
                                  [attr.data-tone]="avatarToneOf(assignee)"
                                  aria-hidden="true"
                                  >{{ initialsOf(assignee) }}</span
                                >
                                <span translate="no">{{ assignee }}</span>
                              </span>
                            } @else {
                              <span class="vd-unassigned" i18n>Unassigned</span>
                            }
                          </td>
                        }
                        <td class="vd-muted max-md:hidden">
                          <time
                            [attr.datetime]="ticket.updatedAt"
                            [title]="ticket.updatedAt | date: 'medium'"
                            >{{ relativeTime(ticket.updatedAt) }}</time
                          >
                        </td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>
              @if (page.totalPages > 1) {
                <nav
                  class="mt-3 flex items-center justify-end gap-1 text-label text-muted tabular-nums max-md:justify-center"
                  aria-label="Pages"
                  i18n-aria-label
                >
                  <span class="mr-1.5 whitespace-nowrap" i18n>
                    <strong class="font-medium text-fg"
                      >{{ firstShown() }}–{{ lastShown() }}</strong
                    >
                    of <strong class="font-medium text-fg">{{ page.totalItems }}</strong>
                  </span>
                  <button
                    class="vd-icon-button size-8 border border-line bg-surface text-fg disabled:cursor-not-allowed disabled:opacity-45"
                    type="button"
                    aria-label="Previous page"
                    i18n-aria-label
                    [disabled]="filters().page <= 1"
                    (click)="goToPage(filters().page - 1)"
                  >
                    <vd-icon name="chevron-left" [size]="16" />
                  </button>
                  <button
                    class="vd-icon-button size-8 border border-line bg-surface text-fg disabled:cursor-not-allowed disabled:opacity-45"
                    type="button"
                    aria-label="Next page"
                    i18n-aria-label
                    [disabled]="filters().page >= page.totalPages"
                    (click)="goToPage(filters().page + 1)"
                  >
                    <vd-icon name="chevron-right" [size]="16" />
                  </button>
                </nav>
              }
            } @else if (!unfiltered()) {
              <div class="vd-empty">
                <span class="vd-empty__icon"><vd-icon name="search" [size]="22" /></span>
                <h2 i18n>Nothing matches these filters</h2>
                <p>{{ noMatchText() }}</p>
                <div class="vd-empty__actions">
                  <button
                    class="vd-action vd-action--secondary"
                    type="button"
                    (click)="clearFilters()"
                    i18n
                  >
                    Clear filters
                  </button>
                </div>
              </div>
            } @else if (staff() && filters().status !== 'ALL') {
              <div class="vd-empty">
                <span class="vd-empty__icon"><vd-icon name="inbox" [size]="22" /></span>
                <h2 i18n>No open tickets</h2>
                <p i18n>Every request has been resolved or closed. New ones will appear here.</p>
                <div class="vd-empty__actions">
                  <button
                    class="vd-action vd-action--secondary"
                    type="button"
                    (click)="changeStatus('ALL')"
                    i18n
                  >
                    Show all tickets
                  </button>
                </div>
              </div>
            } @else {
              <div class="vd-empty">
                <span class="vd-empty__icon"
                  ><vd-icon [name]="staff() ? 'inbox' : 'ticket'" [size]="22"
                /></span>
                @if (staff()) {
                  <h2 i18n>No tickets yet</h2>
                  <p i18n>Requests from customers will appear here, most recent first.</p>
                } @else {
                  <h2 i18n>No requests yet</h2>
                  <p i18n>Open a request and the support team will answer you here.</p>
                }
                <div class="vd-empty__actions">
                  <a class="vd-action" routerLink="new"
                    ><vd-icon name="plus" [size]="16" />{{ newLabel() }}</a
                  >
                </div>
              </div>
            }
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
            <p class="vd-visually-hidden" role="status" i18n>Loading tickets…</p>
            <table class="vd-table" aria-hidden="true">
              <tbody>
                @for (width of placeholders; track $index) {
                  <tr>
                    <td><span class="vd-skeleton" [style.width.px]="width"></span></td>
                    <td><span class="vd-skeleton w-[72px]"></span></td>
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
export class TicketsPage {
  protected readonly active = inject(ActiveOrganization);
  private readonly ticketsService = inject(TicketsService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly titleService = inject(Title);
  private readonly searchInput = viewChild.required<ElementRef<HTMLInputElement>>('search');

  protected readonly staff = computed(() => this.active.capabilities()?.workTickets ?? false);
  protected readonly defaults = computed(() => defaultFilters(this.staff()));
  private readonly params = toSignal(
    this.route.queryParamMap.pipe(
      map((params): Params =>
        Object.fromEntries(params.keys.map((key) => [key, params.getAll(key)])),
      ),
    ),
    { initialValue: {} as Params },
  );
  /** What the address asks for, with anything the API would refuse replaced by the default. */
  protected readonly filters = computed<TicketListFilters>(
    () => filtersFrom(this.params(), this.staff()),
    { equal: sameFilters },
  );
  protected readonly unfiltered = computed(() => isDefault(this.filters(), this.staff()));

  protected readonly result = signal<TicketPage | null>(null);
  protected readonly state = signal<LoadState>('loading');
  protected readonly refreshing = signal(false);
  protected readonly announcement = signal('');
  /** What the search box shows; the address follows it after a short pause. */
  protected readonly searchText = signal('');

  protected readonly firstShown = computed(() => {
    const page = this.result();
    return page && page.items.length ? page.page * page.size + 1 : 0;
  });
  protected readonly lastShown = computed(() => {
    const page = this.result();
    return page ? page.page * page.size + page.items.length : 0;
  });
  /**
   * "No tickets match: open, unassigned and “printer”." The active filters as a list, so the
   * sentence reads well in every language (ADR-0012).
   */
  protected readonly noMatchText = computed(() => {
    const filters = this.filters();
    const locale = activeLocale();
    const parts: string[] = [];
    if (filters.status !== 'ALL') {
      parts.push(labelOf(STATUS_FILTER_OPTIONS, filters.status).toLocaleLowerCase(locale));
    }
    if (filters.assignee !== 'ANYONE') {
      parts.push(labelOf(ASSIGNEE_FILTER_OPTIONS, filters.assignee).toLocaleLowerCase(locale));
    }
    const search = filters.q.trim();
    if (search) {
      parts.push($localize`“${search}:search:”`);
    }
    const list = new Intl.ListFormat(locale, { type: 'conjunction' }).format(parts);
    return this.staff() ? $localize`No tickets match: ${list}:filters:.` : $localize`No requests match: ${list}:filters:.`;
  });
  protected readonly title = computed(() => {
    const organization = this.active.organization();
    return organization ? ticketsLabel(organization.role) : $localize`Tickets`;
  });
  protected readonly newLabel = computed(() => {
    const organization = this.active.organization();
    return organization ? newTicketLabel(organization.role) : $localize`New ticket`;
  });

  protected readonly statusOptions = STATUS_FILTER_OPTIONS;
  protected readonly assigneeOptions = ASSIGNEE_FILTER_OPTIONS;
  protected readonly maxSearch = MAX_SEARCH_LENGTH;
  protected readonly initialsOf = initialsOf;
  protected readonly avatarToneOf = avatarToneOf;
  protected readonly relativeTime = relativeTime;
  protected readonly unreachable = UNREACHABLE_MESSAGE;
  protected readonly placeholders = [260, 210, 300, 180, 240];

  private searchTimer: ReturnType<typeof setTimeout> | undefined;
  /** The search this page last put in the address, so its own change does not reset the box. */
  private sentSearch: string | null = null;
  private loads = 0;
  private loadedOrganization: string | null = null;

  constructor() {
    effect(() => {
      const title = this.title();
      untracked(() => this.titleService.setTitle(`${title} · VernuDesk`));
    });
    effect(() => {
      const q = this.filters().q;
      untracked(() => {
        if (q !== this.sentSearch) {
          this.searchText.set(q);
        }
        this.sentSearch = null;
      });
    });
    effect(() => {
      const organizationId = this.active.organization()?.id;
      const filters = this.filters();
      if (organizationId) {
        untracked(() => void this.load(organizationId, filters));
      }
    });
    inject(DestroyRef).onDestroy(() => clearTimeout(this.searchTimer));
  }

  protected matchOf(subject: string): [string, string, string] | null {
    return matchIn(subject, this.filters().q);
  }

  protected onSearch(value: string): void {
    this.searchText.set(value);
    clearTimeout(this.searchTimer);
    this.searchTimer = setTimeout(() => {
      this.sentSearch = value;
      // Typing replaces the entry in the history instead of adding one per pause.
      this.navigate({ ...this.filters(), q: value, page: 1 }, true);
    }, SEARCH_DELAY_MS);
  }

  protected clearSearch(event?: Event): void {
    if (event && !this.searchText()) {
      return;
    }
    // Escape with text clears the search and goes no further (the shell would close its panels).
    event?.preventDefault();
    event?.stopPropagation();
    clearTimeout(this.searchTimer);
    this.searchText.set('');
    this.navigate({ ...this.filters(), q: '', page: 1 });
    this.searchInput().nativeElement.focus();
  }

  /** A new filter starts again from the first page. */
  protected changeStatus(status: string): void {
    this.navigate({ ...this.filters(), status: status as TicketStatusFilter, page: 1 });
  }

  protected changeAssignee(assignee: string): void {
    this.navigate({ ...this.filters(), assignee: assignee as TicketAssigneeFilter, page: 1 });
  }

  protected clearFilters(): void {
    clearTimeout(this.searchTimer);
    this.searchText.set('');
    this.navigate(this.defaults());
    this.searchInput().nativeElement.focus();
  }

  protected goToPage(page: number): void {
    this.navigate({ ...this.filters(), page });
    const reduce =
      typeof matchMedia === 'function' && matchMedia('(prefers-reduced-motion: reduce)').matches;
    document
      .getElementById('vd-page-title')
      ?.scrollIntoView?.({ block: 'start', behavior: reduce ? 'auto' : 'smooth' });
  }

  /** "/" puts the focus in the search, unless the person is already typing somewhere. */
  protected onKeydown(event: KeyboardEvent): void {
    const target = event.target as HTMLElement | null;
    const typing =
      !!target && (/^(INPUT|TEXTAREA|SELECT)$/.test(target.tagName) || target.isContentEditable);
    if (event.key === '/' && !typing && !event.metaKey && !event.ctrlKey && !event.altKey) {
      event.preventDefault();
      this.searchInput().nativeElement.focus();
    }
  }

  /** The whole row opens the ticket; a click on the subject link is left to the link. */
  protected open(ticket: TicketSummary, event: MouseEvent): void {
    if ((event.target as Element | null)?.closest('a, button')) {
      return;
    }
    void this.router.navigate(['/o', this.active.organization()?.id, 'tickets', ticket.id]);
  }

  protected reload(): void {
    const organizationId = this.active.organization()?.id;
    if (organizationId) {
      void this.load(organizationId, this.filters());
    }
  }

  private navigate(filters: TicketListFilters, replaceUrl = false): void {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: queryParamsOf(filters, this.staff()),
      replaceUrl,
    });
  }

  private async load(organizationId: string, filters: TicketListFilters): Promise<void> {
    const load = ++this.loads;
    const sameOrganization = this.loadedOrganization === organizationId;
    if (!sameOrganization || this.state() !== 'ready') {
      this.result.set(null);
      this.state.set('loading');
    }
    this.refreshing.set(true);
    try {
      const page = await this.ticketsService.list(
        organizationId,
        apiQueryOf(filters, this.staff()),
      );
      if (load !== this.loads) {
        return;
      }
      if (!page.items.length && page.totalItems > 0 && filters.page > 1) {
        // A page past the end (an old link, or tickets that changed): show the last one.
        this.navigate({ ...filters, page: page.totalPages }, true);
        return;
      }
      if (sameOrganization) {
        const first = page.page * page.size + 1;
        this.announcement.set(
          announcementOf(page.totalItems, first, first + page.items.length - 1),
        );
      }
      this.loadedOrganization = organizationId;
      this.result.set(page);
      this.state.set('ready');
    } catch (error) {
      if (load === this.loads && statusOf(error) !== 401) {
        this.state.set('failed');
      }
    } finally {
      if (load === this.loads) {
        this.refreshing.set(false);
      }
    }
  }
}

function labelOf(options: readonly { value: string; label: string }[], value: string): string {
  return options.find((option) => option.value === value)?.label ?? value;
}

/** What a screen reader hears when a new page or filter loads. */
function announcementOf(total: number, first: number, last: number): string {
  if (total === 0) {
    return $localize`No tickets match`;
  }
  return total === 1
    ? $localize`1 ticket, showing ${first}:first: to ${last}:last:`
    : $localize`${total}:total: tickets, showing ${first}:first: to ${last}:last:`;
}
