import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { Router, RouterLink } from '@angular/router';

import { ActiveOrganization } from '../shell/active-organization';
import { avatarToneOf, initialsOf, newTicketLabel, ticketsLabel } from '../shell/navigation';
import { Icon } from '../shared/icon';
import { UNREACHABLE_MESSAGE, statusOf } from '../shared/problem';
import { relativeTime } from '../shared/relative-time';
import { TicketPriorityLabel, TicketStatusBadge } from './ticket-badges';
import { TicketSummary, TicketsService } from './tickets.service';

type LoadState = 'loading' | 'ready' | 'failed';

/**
 * The ticket list (VD-S2-06): the Inbox for the staff, with every ticket of the organization,
 * and "My requests" for a customer, with only their own. The server decides which tickets come
 * back (`tickets:read_all` or `tickets:read_own`); this page only chooses the columns.
 * Most recent first, as the API sends them. Paging and filters arrive with VD-S2-07.
 */
@Component({
  selector: 'vd-tickets-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, RouterLink, Icon, TicketStatusBadge, TicketPriorityLabel],
  template: `
    <div class="vd-page">
      <header class="vd-page-head">
        <div>
          <h1 id="vd-page-title" tabindex="-1">
            {{ title() }}
            @if (tickets(); as list) {
              <span class="vd-count">{{ list.length }}<span class="vd-visually-hidden"> tickets</span></span>
            }
          </h1>
          <p>
            @if (staff()) {
              Requests from {{ active.organization()?.name }}, most recent first.
            } @else {
              Requests you opened with {{ active.organization()?.name }}.
            }
          </p>
        </div>
      </header>

      @switch (state()) {
        @case ('ready') {
          @if (tickets()?.length) {
            <div class="vd-table-wrap">
              <table class="vd-table">
                <caption class="vd-visually-hidden">{{ title() }} of {{ active.organization()?.name }}</caption>
                <thead>
                  <tr>
                    <th scope="col">Subject</th>
                    @if (staff()) {
                      <th scope="col" class="vd-col-optional">Requester</th>
                    }
                    <th scope="col">Status</th>
                    @if (staff()) {
                      <th scope="col" class="vd-col-optional">Priority</th>
                      <th scope="col" class="vd-col-optional">Assignee</th>
                    }
                    <th scope="col" class="vd-col-optional">Updated</th>
                  </tr>
                </thead>
                <tbody>
                  @for (ticket of tickets(); track ticket.id) {
                    <tr class="vd-row-link" (click)="open(ticket, $event)">
                      <td class="subject">
                        <a class="vd-row-link__title" [routerLink]="[ticket.id]">{{ ticket.subject }}</a>
                      </td>
                      @if (staff()) {
                        <td class="vd-col-optional">
                          <span class="vd-person">
                            <span class="vd-avatar" [attr.data-tone]="avatarToneOf(ticket.requesterName)" aria-hidden="true">{{ initialsOf(ticket.requesterName) }}</span>
                            <span translate="no">{{ ticket.requesterName }}</span>
                          </span>
                        </td>
                      }
                      <td><vd-ticket-status [status]="ticket.status" /></td>
                      @if (staff()) {
                        <td class="vd-col-optional"><vd-ticket-priority [priority]="ticket.priority" /></td>
                        <td class="vd-col-optional">
                          @if (ticket.assigneeName; as assignee) {
                            <span class="vd-person">
                              <span class="vd-avatar" [attr.data-tone]="avatarToneOf(assignee)" aria-hidden="true">{{ initialsOf(assignee) }}</span>
                              <span translate="no">{{ assignee }}</span>
                            </span>
                          } @else {
                            <span class="vd-unassigned">Unassigned</span>
                          }
                        </td>
                      }
                      <td class="vd-col-optional vd-muted">
                        <time [attr.datetime]="ticket.updatedAt" [title]="ticket.updatedAt | date: 'medium'">{{ relativeTime(ticket.updatedAt) }}</time>
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          } @else {
            <div class="vd-empty">
              <span class="vd-empty__icon"><vd-icon [name]="staff() ? 'inbox' : 'ticket'" [size]="22" /></span>
              @if (staff()) {
                <h2>No tickets yet</h2>
                <p>Requests from customers will appear here, most recent first.</p>
              } @else {
                <h2>No requests yet</h2>
                <p>Open a request and the support team will answer you here.</p>
              }
              <div class="vd-empty__actions">
                <a class="vd-action" routerLink="new"><vd-icon name="plus" [size]="16" />{{ newLabel() }}</a>
              </div>
            </div>
          }
        }
        @case ('failed') {
          <div class="vd-alert" role="alert">
            <vd-icon name="alert" [size]="18" />
            <span>{{ unreachable }}</span>
          </div>
          <div class="retry">
            <button class="vd-action vd-action--secondary" type="button" (click)="reload()">
              <vd-icon name="refresh" [size]="16" />
              Try again
            </button>
          </div>
        }
        @default {
          <div class="vd-table-wrap" aria-busy="true">
            <p class="vd-visually-hidden" role="status">Loading tickets…</p>
            <table class="vd-table" aria-hidden="true">
              <tbody>
                @for (width of placeholders; track $index) {
                  <tr>
                    <td><span class="vd-skeleton" [style.width.px]="width"></span></td>
                    <td><span class="vd-skeleton" style="width: 72px"></span></td>
                    <td class="vd-col-optional"><span class="vd-skeleton" style="width: 56px"></span></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        }
      }
    </div>
  `,
  styles: `
    .subject {
      min-width: 240px;
    }
    .retry {
      margin-top: var(--vd-space-3);
    }
    @media (max-width: 760px) {
      .subject {
        min-width: 0;
      }
    }
  `,
})
export class TicketsPage {
  protected readonly active = inject(ActiveOrganization);
  private readonly ticketsService = inject(TicketsService);
  private readonly router = inject(Router);
  private readonly titleService = inject(Title);

  protected readonly tickets = signal<TicketSummary[] | null>(null);
  protected readonly state = signal<LoadState>('loading');
  protected readonly staff = computed(() => this.active.capabilities()?.workTickets ?? false);
  protected readonly title = computed(() => {
    const organization = this.active.organization();
    return organization ? ticketsLabel(organization.role) : 'Tickets';
  });
  protected readonly newLabel = computed(() => {
    const organization = this.active.organization();
    return organization ? newTicketLabel(organization.role) : 'New ticket';
  });
  protected readonly initialsOf = initialsOf;
  protected readonly avatarToneOf = avatarToneOf;
  protected readonly relativeTime = relativeTime;
  protected readonly unreachable = UNREACHABLE_MESSAGE;
  protected readonly placeholders = [260, 210, 300, 180, 240];

  constructor() {
    effect(() => {
      const organizationId = this.active.organization()?.id;
      const title = this.title();
      untracked(() => this.titleService.setTitle(`${title} · VernuDesk`));
      if (organizationId) {
        untracked(() => void this.load(organizationId));
      }
    });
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
      void this.load(organizationId);
    }
  }

  private async load(organizationId: string): Promise<void> {
    this.tickets.set(null);
    this.state.set('loading');
    try {
      this.tickets.set(await this.ticketsService.list(organizationId));
      this.state.set('ready');
    } catch (error) {
      if (statusOf(error) !== 401) {
        this.state.set('failed');
      }
    }
  }
}
