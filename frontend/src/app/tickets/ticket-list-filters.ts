import { Params } from '@angular/router';

import { SelectOption } from '../shared/select';
import { TicketAssigneeFilter, TicketListQuery, TicketStatusFilter } from './tickets.service';

/**
 * Filters of the ticket list (VD-S2-07), kept in the address so that reloading, sharing a link
 * and the back button show the same list. Pages count from 1 here and from 0 in the API.
 * Anything the address holds that the API would refuse falls back to the default, so a typed or
 * stale link still opens a list. The server still decides which tickets each account can see.
 */
export interface TicketListFilters {
  status: TicketStatusFilter;
  assignee: TicketAssigneeFilter;
  q: string;
  page: number;
}

export const TICKETS_PER_PAGE = 25;
export const MAX_SEARCH_LENGTH = 200;

const STATUS_FILTERS: readonly TicketStatusFilter[] = [
  'OPEN',
  'NEW',
  'IN_PROGRESS',
  'RESOLVED',
  'CLOSED',
  'ALL',
];
const ASSIGNEE_FILTERS: readonly TicketAssigneeFilter[] = ['ANYONE', 'ME', 'UNASSIGNED'];

export const STATUS_FILTER_OPTIONS: readonly SelectOption[] = [
  { value: 'OPEN', label: $localize`:Ticket status filter:Open`, hint: $localize`New and in progress` },
  { value: 'NEW', label: $localize`:Ticket status:New` },
  { value: 'IN_PROGRESS', label: $localize`:Ticket status:In progress` },
  { value: 'RESOLVED', label: $localize`:Ticket status:Resolved` },
  { value: 'CLOSED', label: $localize`:Ticket status:Closed` },
  { value: 'ALL', label: $localize`:Ticket status filter:All`, hint: $localize`Any status` },
];

export const ASSIGNEE_FILTER_OPTIONS: readonly SelectOption[] = [
  { value: 'ANYONE', label: $localize`Anyone` },
  { value: 'ME', label: $localize`Assigned to me` },
  { value: 'UNASSIGNED', label: $localize`Unassigned` },
];

/** The staff start on the work still to do; a customer sees all of their requests. */
export function defaultFilters(staff: boolean): TicketListFilters {
  return { status: staff ? 'OPEN' : 'ALL', assignee: 'ANYONE', q: '', page: 1 };
}

export function filtersFrom(params: Params, staff: boolean): TicketListFilters {
  const defaults = defaultFilters(staff);
  const status = one(params['status']);
  const assignee = one(params['assignee']);
  const page = Number(one(params['page']));
  return {
    status: STATUS_FILTERS.includes(status as TicketStatusFilter)
      ? (status as TicketStatusFilter)
      : defaults.status,
    assignee:
      staff && ASSIGNEE_FILTERS.includes(assignee as TicketAssigneeFilter)
        ? (assignee as TicketAssigneeFilter)
        : 'ANYONE',
    q: (one(params['q']) ?? '').slice(0, MAX_SEARCH_LENGTH),
    page: Number.isSafeInteger(page) && page >= 1 ? page : 1,
  };
}

/** Query parameters for the address: a default value is left out (null removes it). */
export function queryParamsOf(filters: TicketListFilters, staff: boolean): Params {
  const defaults = defaultFilters(staff);
  return {
    status: filters.status === defaults.status ? null : filters.status,
    assignee: filters.assignee === defaults.assignee ? null : filters.assignee,
    q: filters.q.trim() ? filters.q : null,
    page: filters.page > 1 ? filters.page : null,
  };
}

/** The API call. The status always goes, because the API's own default is ALL. */
export function apiQueryOf(filters: TicketListFilters, staff: boolean): TicketListQuery {
  return {
    status: filters.status,
    assignee: staff && filters.assignee !== 'ANYONE' ? filters.assignee : undefined,
    q: filters.q.trim() ? filters.q : undefined,
    page: filters.page - 1,
    size: TICKETS_PER_PAGE,
  };
}

export function isDefault(filters: TicketListFilters, staff: boolean): boolean {
  const defaults = defaultFilters(staff);
  return (
    filters.status === defaults.status &&
    filters.assignee === defaults.assignee &&
    !filters.q.trim()
  );
}

export function sameFilters(a: TicketListFilters, b: TicketListFilters): boolean {
  return a.status === b.status && a.assignee === b.assignee && a.q === b.q && a.page === b.page;
}

/**
 * The subject split around the first case-insensitive match of the search, as the server
 * matched it, or null when the search is empty or does not occur in it.
 */
export function matchIn(subject: string, search: string): [string, string, string] | null {
  const needle = search.trim().toLowerCase();
  if (!needle) {
    return null;
  }
  const at = subject.toLowerCase().indexOf(needle);
  if (at < 0) {
    return null;
  }
  return [
    subject.slice(0, at),
    subject.slice(at, at + needle.length),
    subject.slice(at + needle.length),
  ];
}

function one(value: unknown): string | undefined {
  return Array.isArray(value) ? value[0] : typeof value === 'string' ? value : undefined;
}
