import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

export type TicketStatus = 'NEW' | 'IN_PROGRESS' | 'RESOLVED' | 'CLOSED';
export type TicketPriority = 'LOW' | 'MEDIUM' | 'HIGH';
export type CommentVisibility = 'PUBLIC' | 'INTERNAL';

/** A ticket in a list, as `GET …/tickets` returns it in `TicketPage.items`. People come as membership and display name. */
export interface TicketSummary {
  id: string;
  subject: string;
  status: TicketStatus;
  priority: TicketPriority;
  requesterMembershipId: string;
  requesterName: string;
  assigneeMembershipId: string | null;
  assigneeName: string | null;
  createdAt: string;
  updatedAt: string;
}

/** One ticket with its description. */
export interface TicketDetails extends TicketSummary {
  description: string;
}

export interface TicketComment {
  id: string;
  ticketId: string;
  authorMembershipId: string;
  authorName: string;
  visibility: CommentVisibility;
  body: string;
  createdAt: string;
}

/** An attachment's metadata. `commentId` is null for files of the ticket itself. */
export interface TicketAttachment {
  id: string;
  ticketId: string;
  commentId: string | null;
  uploaderMembershipId: string;
  uploaderName: string;
  filename: string;
  contentType: string;
  sizeBytes: number;
  visibility: CommentVisibility;
  createdAt: string;
}

export type TicketStatusFilter = 'OPEN' | TicketStatus | 'ALL';
export type TicketAssigneeFilter = 'ANYONE' | 'ME' | 'UNASSIGNED';

/** Filters and page of `GET …/tickets` (VD-S2-07). Left out, the server uses ALL, ANYONE, page 0 and size 25. */
export interface TicketListQuery {
  status?: TicketStatusFilter;
  /** Staff only: a customer's list is always their own requests. */
  assignee?: TicketAssigneeFilter;
  /** Case-insensitive match on the subject, at most 200 characters. */
  q?: string;
  /** Counted from 0. */
  page?: number;
  size?: number;
}

/** One page of tickets, newest first, with the totals for the same filters. */
export interface TicketPage {
  items: TicketSummary[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface NewTicket {
  subject: string;
  description: string;
  /** Staff only (VD-040): the server answers 403 if a customer sends it. */
  priority?: TicketPriority;
}

/**
 * Tickets, comments and attachments of one organization (VD-S2-02 to VD-S2-05). The server
 * authorizes every call: a customer only reaches their own tickets and never internal notes,
 * whatever this client asks for.
 */
@Injectable({ providedIn: 'root' })
export class TicketsService {
  private readonly http = inject(HttpClient);

  list(organizationId: string, query: TicketListQuery = {}): Promise<TicketPage> {
    const params: Record<string, string> = {};
    for (const [name, value] of Object.entries(query)) {
      if (value !== undefined && value !== '') {
        params[name] = String(value);
      }
    }
    return firstValueFrom(this.http.get<TicketPage>(this.base(organizationId), { params }));
  }

  get(organizationId: string, ticketId: string): Promise<TicketDetails> {
    return firstValueFrom(this.http.get<TicketDetails>(this.ticket(organizationId, ticketId)));
  }

  create(organizationId: string, ticket: NewTicket): Promise<TicketDetails> {
    return firstValueFrom(this.http.post<TicketDetails>(this.base(organizationId), ticket));
  }

  assign(organizationId: string, ticketId: string, membershipId: string): Promise<TicketDetails> {
    return firstValueFrom(
      this.http.put<TicketDetails>(`${this.ticket(organizationId, ticketId)}/assignee`, { membershipId }),
    );
  }

  unassign(organizationId: string, ticketId: string): Promise<TicketDetails> {
    return firstValueFrom(this.http.delete<TicketDetails>(`${this.ticket(organizationId, ticketId)}/assignee`));
  }

  changeStatus(organizationId: string, ticketId: string, status: TicketStatus): Promise<TicketDetails> {
    return firstValueFrom(this.http.put<TicketDetails>(`${this.ticket(organizationId, ticketId)}/status`, { status }));
  }

  changePriority(organizationId: string, ticketId: string, priority: TicketPriority): Promise<TicketDetails> {
    return firstValueFrom(
      this.http.put<TicketDetails>(`${this.ticket(organizationId, ticketId)}/priority`, { priority }),
    );
  }

  comments(organizationId: string, ticketId: string): Promise<TicketComment[]> {
    return firstValueFrom(this.http.get<TicketComment[]>(`${this.ticket(organizationId, ticketId)}/comments`));
  }

  comment(organizationId: string, ticketId: string, body: string, visibility: CommentVisibility): Promise<TicketComment> {
    return firstValueFrom(
      this.http.post<TicketComment>(`${this.ticket(organizationId, ticketId)}/comments`, { body, visibility }),
    );
  }

  attachments(organizationId: string, ticketId: string): Promise<TicketAttachment[]> {
    return firstValueFrom(this.http.get<TicketAttachment[]>(`${this.ticket(organizationId, ticketId)}/attachments`));
  }

  /** Files of the ticket (no `commentId`) or of one of the account's comments. */
  upload(organizationId: string, ticketId: string, files: readonly File[], commentId?: string): Promise<TicketAttachment[]> {
    const form = new FormData();
    files.forEach((file) => form.append('files', file, file.name));
    const params: Record<string, string> = commentId ? { commentId } : {};
    return firstValueFrom(
      this.http.post<TicketAttachment[]>(`${this.ticket(organizationId, ticketId)}/attachments`, form, { params }),
    );
  }

  /**
   * Where the file downloads from. Same origin, so the session cookie goes with it and the server
   * checks access before sending the bytes; there is no public link to a file.
   */
  contentUrl(organizationId: string, ticketId: string, attachmentId: string): string {
    return `${this.ticket(organizationId, ticketId)}/attachments/${encodeURIComponent(attachmentId)}/content`;
  }

  private base(organizationId: string): string {
    return `/api/organizations/${encodeURIComponent(organizationId)}/tickets`;
  }

  private ticket(organizationId: string, ticketId: string): string {
    return `${this.base(organizationId)}/${encodeURIComponent(ticketId)}`;
  }
}
