import { ChangeDetectionStrategy, Component, DestroyRef, computed, effect, inject, input, signal, untracked, viewChild } from '@angular/core';
import { DOCUMENT, DatePipe } from '@angular/common';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';

import { AuthService } from '../auth/auth.service';
import { OrganizationMember, OrganizationsService } from '../organizations/organizations.service';
import { ActiveOrganization } from '../shell/active-organization';
import { avatarToneOf, initialsOf, newTicketLabel, ticketsLabel } from '../shell/navigation';
import { ShellCrumb } from '../shell/shell-crumb';
import { SHORT_DATE_TIME } from '../shared/date-formats';
import { Icon } from '../shared/icon';
import { Select, SelectOption } from '../shared/select';
import { UNREACHABLE_MESSAGE, detailOf, statusOf } from '../shared/problem';
import { relativeTime } from '../shared/relative-time';
import { CreatedTicketState } from './new-ticket.page';
import { TicketPriorityLabel, TicketStatusBadge } from './ticket-badges';
import { CommentDraft, TicketComposer } from './ticket-composer';
import { PRIORITIES, PRIORITY_LABELS, STATUS_LABELS, Transition, fileSize, isImage, transitionsFrom } from './ticket-rules';
import {
  CommentVisibility,
  TicketAttachment,
  TicketComment,
  TicketDetails,
  TicketPriority,
  TicketStatus,
  TicketsService,
} from './tickets.service';

type LoadState = 'loading' | 'ready' | 'missing' | 'failed';
type Busy = 'status' | 'assignee' | 'priority' | 'comment' | null;

const NOTE_TIMEOUT_MS = 5000;
const ASSIGNABLE = new Set(['OWNER', 'ADMIN', 'AGENT']);

/**
 * One ticket (VD-S2-06, disposition "Page"): the conversation on the left and its properties on
 * the right. Staff change the status through the allowed steps only (VD-041), assign it, change
 * its priority and reply or add internal notes (VD-042). A customer sees their own request with
 * its public replies and answers in it.
 *
 * Everything shown comes from the server, which authorizes each call: a ticket that isn't the
 * account's to read answers 404, the same as one that doesn't exist, and internal notes never
 * reach a customer. The controls only reflect the rules; a 409 from the server is shown as it
 * comes and the ticket is read again.
 */
@Component({
  selector: 'vd-ticket-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, RouterLink, Icon, Select, TicketStatusBadge, TicketPriorityLabel, TicketComposer],
  templateUrl: './ticket.page.html',
  host: { '(document:keydown.escape)': 'cancelClose()' },
})
export class TicketPage {
  /** From the route. Never trusted: the server answers 404 for a ticket the account can't read. */
  readonly ticketId = input.required<string>();

  protected readonly active = inject(ActiveOrganization);
  private readonly auth = inject(AuthService);
  private readonly ticketsService = inject(TicketsService);
  private readonly organizations = inject(OrganizationsService);
  private readonly document = inject(DOCUMENT);
  private readonly crumb = inject(ShellCrumb);
  private readonly titleService = inject(Title);

  protected readonly ticket = signal<TicketDetails | null>(null);
  protected readonly comments = signal<TicketComment[]>([]);
  protected readonly attachments = signal<TicketAttachment[]>([]);
  protected readonly staffMembers = signal<OrganizationMember[]>([]);
  protected readonly state = signal<LoadState>('loading');
  protected readonly busy = signal<Busy>(null);
  protected readonly confirmingClose = signal(false);
  protected readonly note = signal<string | null>(null);
  protected readonly actionError = signal<string | null>(null);
  protected readonly composeMode = signal<CommentVisibility>('PUBLIC');
  protected readonly freshComment = signal<string | null>(null);
  private readonly composer = viewChild<TicketComposer>('composer');

  protected readonly priorityLabels = PRIORITY_LABELS;
  protected readonly priorityOptions: readonly SelectOption[] = PRIORITIES.map((priority) => ({ value: priority, label: PRIORITY_LABELS[priority] }));
  protected readonly initialsOf = initialsOf;
  protected readonly avatarToneOf = avatarToneOf;
  protected readonly relativeTime = relativeTime;
  protected readonly fileSize = fileSize;
  protected readonly isImage = isImage;
  protected readonly unreachable = UNREACHABLE_MESSAGE;
  protected readonly shortDateTime = SHORT_DATE_TIME;

  protected readonly staff = computed(() => this.active.capabilities()?.workTickets ?? false);
  protected readonly listLabel = computed(() => {
    const organization = this.active.organization();
    return organization ? ticketsLabel(organization.role) : $localize`Tickets`;
  });
  protected readonly newLabel = computed(() => {
    const organization = this.active.organization();
    return organization ? newTicketLabel(organization.role) : $localize`New request`;
  });
  protected readonly detailsLabel = computed(() => (this.staff() ? $localize`Ticket properties` : $localize`Request details`));
  protected readonly closed = computed(() => this.ticket()?.status === 'CLOSED');
  protected readonly transitions = computed<Transition[]>(() => {
    const ticket = this.ticket();
    return ticket ? transitionsFrom(ticket.status) : [];
  });
  /** Files of the ticket itself, shown with its description. */
  protected readonly ticketFiles = computed(() => this.attachments().filter((file) => !file.commentId));
  protected readonly filesByComment = computed(() => {
    const byComment = new Map<string, TicketAttachment[]>();
    for (const file of this.attachments()) {
      if (file.commentId) {
        byComment.set(file.commentId, [...(byComment.get(file.commentId) ?? []), file]);
      }
    }
    return byComment;
  });
  /** Active staff, plus the current assignee if they are no longer active, so the picker shows them. */
  protected readonly assigneeOptions = computed(() => {
    const ticket = this.ticket();
    const options = this.staffMembers().map((member) => ({ id: member.membershipId, name: member.displayName, me: member.userId === this.auth.account()?.id }));
    if (ticket?.assigneeMembershipId && !options.some((option) => option.id === ticket.assigneeMembershipId)) {
      options.unshift({ id: ticket.assigneeMembershipId, name: ticket.assigneeName ?? $localize`Former member`, me: false });
    }
    return options;
  });
  protected readonly assigneeSelectOptions = computed<SelectOption[]>(() => [
    { value: '', label: $localize`Unassigned` },
    ...this.assigneeOptions().map((option) => ({
      value: option.id,
      label: option.me ? $localize`${option.name}:name: (you)` : option.name,
    })),
  ]);
  protected readonly myMembershipId = computed(
    () => this.staffMembers().find((member) => member.userId === this.auth.account()?.id)?.membershipId ?? null,
  );

  private noteTimer: ReturnType<typeof setTimeout> | undefined;
  private readonly arrival = (this.document.defaultView?.history.state ?? {}) as CreatedTicketState;

  constructor() {
    effect(() => {
      const organizationId = this.active.organization()?.id;
      const ticketId = this.ticketId();
      if (organizationId) {
        untracked(() => void this.load(organizationId, ticketId));
      }
    });
    const destroy = inject(DestroyRef);
    destroy.onDestroy(() => {
      clearTimeout(this.noteTimer);
      this.crumb.set(null);
    });
  }

  protected statusLabel(status: TicketStatus): string {
    return STATUS_LABELS[status];
  }

  protected filesOf(comment: TicketComment): TicketAttachment[] {
    return this.filesByComment().get(comment.id) ?? [];
  }

  protected downloadLabel(file: TicketAttachment): string {
    return $localize`Download ${file.filename}:file:`;
  }

  protected downloadUrl(file: TicketAttachment): string {
    return this.ticketsService.contentUrl(this.active.organization()?.id ?? '', file.ticketId, file.id);
  }

  protected isMe(membershipId: string): boolean {
    return membershipId === this.myMembershipId() || (!this.staff() && membershipId === this.ticket()?.requesterMembershipId);
  }

  // ---- Status, assignment and priority (staff) ----

  protected choose(transition: Transition): void {
    if (transition.final) {
      this.confirmingClose.set(true);
      this.focus('#close-confirm');
    } else {
      void this.changeStatus(transition.to);
    }
  }

  protected cancelClose(): void {
    if (this.confirmingClose()) {
      this.confirmingClose.set(false);
      this.focus('#transition-CLOSED');
    }
  }

  protected async changeStatus(status: TicketStatus): Promise<void> {
    await this.act(
      'status',
      (organizationId, ticketId) => this.ticketsService.changeStatus(organizationId, ticketId, status),
      $localize`Status changed to ${STATUS_LABELS[status]}:status:.`,
    );
    this.confirmingClose.set(false);
    if (this.closed()) {
      this.composeMode.set('INTERNAL');
    }
    this.focus('.transitions .vd-action, #ticket-title');
  }

  protected async assign(membershipId: string): Promise<void> {
    const name = this.assigneeOptions().find((option) => option.id === membershipId)?.name;
    await this.act(
      'assignee',
      (organizationId, ticketId) =>
        membershipId ? this.ticketsService.assign(organizationId, ticketId, membershipId) : this.ticketsService.unassign(organizationId, ticketId),
      !membershipId
        ? $localize`The ticket is unassigned.`
        : membershipId === this.myMembershipId()
          ? $localize`Assigned to you.`
          : $localize`Assigned to ${name}:name:.`,
    );
  }

  protected async assignToMe(): Promise<void> {
    const mine = this.myMembershipId();
    if (mine) {
      await this.assign(mine);
      this.focus('#ticket-assignee');
    }
  }

  protected async changePriority(priority: string): Promise<void> {
    await this.act(
      'priority',
      (organizationId, ticketId) => this.ticketsService.changePriority(organizationId, ticketId, priority as TicketPriority),
      $localize`Priority changed to ${PRIORITY_LABELS[priority as TicketPriority]}:priority:.`,
    );
  }

  // ---- Conversation ----

  protected async send(draft: CommentDraft): Promise<void> {
    const organizationId = this.active.organization()?.id;
    const ticket = this.ticket();
    if (!organizationId || !ticket || this.busy()) {
      return;
    }
    const internal = draft.visibility === 'INTERNAL';
    this.busy.set('comment');
    this.actionError.set(null);
    try {
      const comment = await this.ticketsService.comment(organizationId, ticket.id, draft.body, draft.visibility);
      this.comments.update((comments) => [...comments, comment]);
      this.freshComment.set(comment.id);
      this.composer()?.clear();
      let message = internal ? $localize`Internal note added.` : $localize`Reply sent.`;
      if (draft.files.length) {
        try {
          const uploaded = await this.ticketsService.upload(organizationId, ticket.id, draft.files, comment.id);
          this.attachments.update((attachments) => [...attachments, ...uploaded]);
        } catch (error) {
          message = '';
          const reason = detailOf(error) ?? $localize`they couldn't be sent.`;
          this.actionError.set(
            internal
              ? $localize`The note was added, but the files were not attached: ${reason}:reason:`
              : $localize`The reply was sent, but the files were not attached: ${reason}:reason:`,
          );
        }
      }
      if (message) {
        this.showNote(message);
      }
      // The ticket's "updated" time moved; read it again quietly.
      void this.refreshTicket(organizationId, ticket.id);
      this.composer()?.focus();
    } catch (error) {
      this.handleActionError(error, organizationId, ticket.id);
    } finally {
      this.busy.set(null);
    }
  }

  // ---- Loading ----

  protected reload(): void {
    const organizationId = this.active.organization()?.id;
    if (organizationId) {
      void this.load(organizationId, this.ticketId());
    }
  }

  private async load(organizationId: string, ticketId: string): Promise<void> {
    this.state.set('loading');
    this.ticket.set(null);
    this.crumb.set(null);
    this.confirmingClose.set(false);
    try {
      const [ticket, comments, attachments] = await Promise.all([
        this.ticketsService.get(organizationId, ticketId),
        this.ticketsService.comments(organizationId, ticketId),
        this.ticketsService.attachments(organizationId, ticketId),
      ]);
      this.ticket.set(ticket);
      this.comments.set(comments);
      this.attachments.set(attachments);
      this.composeMode.set(ticket.status === 'CLOSED' && this.staff() ? 'INTERNAL' : 'PUBLIC');
      this.state.set('ready');
      this.crumb.set(ticket.subject);
      this.titleService.setTitle(`${ticket.subject} · VernuDesk`);
      if (this.arrival.notice) {
        this.showNote(this.arrival.notice);
        this.arrival.notice = undefined;
      }
      if (this.arrival.uploadError) {
        this.actionError.set(this.arrival.uploadError);
        this.arrival.uploadError = undefined;
      }
      this.focus('#ticket-title');
      if (this.staff()) {
        void this.loadStaff(organizationId);
      }
    } catch (error) {
      const status = statusOf(error);
      if (status === 404 || status === 400) {
        this.state.set('missing');
        this.titleService.setTitle($localize`Ticket not found · VernuDesk`);
      } else if (status !== 401) {
        this.state.set('failed');
      }
    }
  }

  /** The people a ticket can be assigned to. Without the list, the picker still shows the assignee. */
  private async loadStaff(organizationId: string): Promise<void> {
    try {
      const members = await this.organizations.members(organizationId);
      this.staffMembers.set(members.filter((member) => ASSIGNABLE.has(member.role)).sort((a, b) => a.displayName.localeCompare(b.displayName)));
    } catch {
      this.staffMembers.set([]);
    }
  }

  private async refreshTicket(organizationId: string, ticketId: string): Promise<void> {
    try {
      this.ticket.set(await this.ticketsService.get(organizationId, ticketId));
    } catch {
      // The page keeps what it has; the next action reads it again.
    }
  }

  private async act(
    busy: Exclude<Busy, null>,
    call: (organizationId: string, ticketId: string) => Promise<TicketDetails>,
    success: string,
  ): Promise<void> {
    const organizationId = this.active.organization()?.id;
    const ticket = this.ticket();
    if (!organizationId || !ticket || this.busy()) {
      return;
    }
    this.busy.set(busy);
    this.actionError.set(null);
    try {
      this.ticket.set(await call(organizationId, ticket.id));
      this.showNote(success);
    } catch (error) {
      this.handleActionError(error, organizationId, ticket.id);
    } finally {
      this.busy.set(null);
    }
  }

  private handleActionError(error: unknown, organizationId: string, ticketId: string): void {
    const status = statusOf(error);
    if (status === 401) {
      return;
    }
    if (status === 409 || status === 400 || status === 403) {
      this.actionError.set(detailOf(error) ?? $localize`That change is not allowed right now.`);
      // Someone else may have changed the ticket: show its current state.
      void this.refreshTicket(organizationId, ticketId);
    } else if (status === 404) {
      this.state.set('missing');
    } else {
      this.actionError.set(UNREACHABLE_MESSAGE);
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
          element.focus({ preventScroll: selector.trim() === '#ticket-title' });
          return;
        }
      }
    });
  }
}
