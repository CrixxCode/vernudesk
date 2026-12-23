import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { httpError, query, settle, textOf } from '../../testing/dom';
import { AccountOrganization } from '../organizations/organizations.service';
import { ActiveOrganization } from '../shell/active-organization';
import { TicketsPage } from './tickets.page';
import { TicketPage, TicketSummary, TicketsService } from './tickets.service';

export function summary(overrides: Partial<TicketSummary> = {}): TicketSummary {
  return {
    id: 't-1',
    subject: 'Printer offline',
    status: 'NEW',
    priority: 'HIGH',
    requesterMembershipId: 'm-customer',
    requesterName: 'Maya Chen',
    assigneeMembershipId: null,
    assigneeName: null,
    createdAt: '2026-12-21T09:00:00Z',
    updatedAt: '2026-12-21T09:10:00Z',
    ...overrides,
  };
}

function pageOf(items: TicketSummary[], overrides: Partial<TicketPage> = {}): TicketPage {
  const totalItems = overrides.totalItems ?? items.length;
  return {
    items,
    page: 0,
    size: 25,
    totalItems,
    totalPages: Math.ceil(totalItems / 25),
    ...overrides,
  };
}

const OPEN = { status: 'OPEN', assignee: undefined, q: undefined, page: 0, size: 25 };

describe('TicketsPage', () => {
  const agentOrg: AccountOrganization = {
    id: 'org-1',
    slug: 'demo',
    name: 'Demo Support',
    role: 'AGENT',
  };
  const customerOrg: AccountOrganization = { ...agentOrg, role: 'CUSTOMER' };
  let list: ReturnType<typeof vi.fn>;

  async function render(organization: AccountOrganization, address = '/') {
    TestBed.configureTestingModule({
      imports: [TicketsPage],
      providers: [
        provideRouter([]),
        ActiveOrganization,
        { provide: TicketsService, useValue: { list } },
      ],
    });
    await TestBed.inject(Router).navigateByUrl(address);
    TestBed.inject(ActiveOrganization).set(organization);
    const fixture = TestBed.createComponent(TicketsPage);
    await settle(fixture);
    return fixture;
  }
  type Fixture = Awaited<ReturnType<typeof render>>;

  const element = (fixture: Fixture) => fixture.nativeElement as HTMLElement;
  const headers = (fixture: Fixture) =>
    [...element(fixture).querySelectorAll('th')].map((cell) => cell.textContent?.trim());
  const rows = (fixture: Fixture) => element(fixture).querySelectorAll('tbody tr');
  const url = () => TestBed.inject(Router).url;
  const lastQuery = () => list.mock.lastCall?.[1];
  const pages = (fixture: Fixture) =>
    query(fixture, 'nav[aria-label=Pages]').textContent?.replace(/\s+/g, ' ').trim();

  async function settleTwice(fixture: Fixture) {
    await settle(fixture);
    await settle(fixture);
  }

  async function choose(fixture: Fixture, selector: string, label: string) {
    query<HTMLElement>(fixture, selector).click();
    await settle(fixture);
    const option = [...document.querySelectorAll<HTMLElement>('[role=option]')].find(
      (item) => item.querySelector('.truncate')?.textContent?.trim() === label,
    );
    if (!option) {
      throw new Error(`No option "${label}" in ${selector}`);
    }
    option.click();
    await settleTwice(fixture);
  }

  async function search(fixture: Fixture, text: string) {
    const input = query<HTMLInputElement>(fixture, '#ticket-search');
    input.value = text;
    input.dispatchEvent(new Event('input'));
    await new Promise((resolve) => setTimeout(resolve, 300));
    await settleTwice(fixture);
  }

  beforeEach(() => {
    list = vi.fn();
  });

  it('shows the staff the open tickets first, with requester, priority and assignee', async () => {
    list.mockResolvedValue(
      pageOf([
        summary(),
        summary({
          id: 't-2',
          subject: 'Invoice missing',
          status: 'IN_PROGRESS',
          assigneeMembershipId: 'm-a',
          assigneeName: 'Sam Okafor',
        }),
      ]),
    );

    const fixture = await render(agentOrg);

    expect(list).toHaveBeenCalledWith('org-1', OPEN);
    expect(query(fixture, 'h1').textContent).toContain('Inbox');
    expect(query(fixture, '.vd-count').textContent?.trim()).toBe('2 tickets');
    expect(headers(fixture)).toEqual([
      'Subject',
      'Requester',
      'Status',
      'Priority',
      'Assignee',
      'Updated',
    ]);
    expect(rows(fixture)[0].textContent).toContain('Maya Chen');
    expect(rows(fixture)[0].textContent).toContain('High');
    expect(rows(fixture)[0].textContent).toContain('Unassigned');
    expect(rows(fixture)[1].textContent).toContain('In progress');
    expect(rows(fixture)[1].textContent).toContain('Sam Okafor');
    expect(query(fixture, 'tbody a').getAttribute('href')).toBe('/t-1');
    expect(query(fixture, '#ticket-status-filter').textContent).toContain('Status');
    expect(query(fixture, '#ticket-status-filter').textContent).toContain('Open');
    expect(query(fixture, '#ticket-assignee-filter').textContent).toContain('Anyone');
    expect(element(fixture).querySelector('.vd-action--ghost')).toBeNull();
    expect(element(fixture).querySelector('nav[aria-label=Pages]')).toBeNull();
  });

  it('shows a customer all their requests, without an assignee filter', async () => {
    list.mockResolvedValue(pageOf([summary()]));

    const fixture = await render(customerOrg);

    expect(list).toHaveBeenCalledWith('org-1', { ...OPEN, status: 'ALL' });
    expect(query(fixture, 'h1').textContent).toContain('My requests');
    expect(headers(fixture)).toEqual(['Subject', 'Status', 'Updated']);
    expect(textOf(fixture)).not.toContain('Maya Chen');
    expect(element(fixture).querySelector('#ticket-assignee-filter')).toBeNull();
    expect(query(fixture, '#ticket-status-filter').textContent).toContain('All');
  });

  it('reads the filters from the address', async () => {
    list.mockResolvedValue(
      pageOf([summary({ subject: 'Cannot print the PDF' })], { page: 1, totalItems: 30 }),
    );

    const fixture = await render(agentOrg, '/?status=RESOLVED&assignee=ME&q=pdf&page=2');

    expect(list).toHaveBeenCalledWith('org-1', {
      status: 'RESOLVED',
      assignee: 'ME',
      q: 'pdf',
      page: 1,
      size: 25,
    });
    expect(query<HTMLInputElement>(fixture, '#ticket-search').value).toBe('pdf');
    expect(query(fixture, 'tbody mark').textContent).toBe('PDF');
    expect(query(fixture, '#ticket-assignee-filter').textContent).toContain('Assigned to me');
  });

  it('ignores in the address what the API would refuse', async () => {
    list.mockResolvedValue(pageOf([summary()]));

    await render(customerOrg, '/?status=reopened&assignee=ME&page=zero');

    expect(list).toHaveBeenCalledWith('org-1', { ...OPEN, status: 'ALL' });
  });

  it('filters by status and assignee from the first page, and keeps them in the address', async () => {
    list.mockResolvedValue(pageOf([summary()], { totalItems: 60 }));
    const fixture = await render(agentOrg, '/?page=2');

    await choose(fixture, '#ticket-status-filter', 'Closed');

    expect(url()).toBe('/?status=CLOSED');
    expect(lastQuery()).toEqual({ ...OPEN, status: 'CLOSED' });

    await choose(fixture, '#ticket-assignee-filter', 'Unassigned');

    expect(url()).toBe('/?status=CLOSED&assignee=UNASSIGNED');
    expect(lastQuery()).toEqual({ ...OPEN, status: 'CLOSED', assignee: 'UNASSIGNED' });
    expect(query(fixture, '#ticket-status-filter').getAttribute('data-changed')).toBe('true');

    query<HTMLButtonElement>(fixture, '.vd-action--ghost').click();
    await settleTwice(fixture);

    expect(url()).toBe('/');
    expect(lastQuery()).toEqual(OPEN);
  });

  it('searches the subject after a pause, without a history entry per pause', async () => {
    list.mockResolvedValue(pageOf([summary()]));
    const fixture = await render(agentOrg);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate');

    await search(fixture, 'printer');

    expect(url()).toBe('/?q=printer');
    expect(navigate.mock.lastCall?.[1]).toMatchObject({ replaceUrl: true });
    expect(lastQuery()).toEqual({ ...OPEN, q: 'printer' });
    expect(query(fixture, 'tbody mark').textContent).toBe('Printer');
    expect(query<HTMLInputElement>(fixture, '#ticket-search').value).toBe('printer');

    query<HTMLButtonElement>(fixture, '[aria-label="Clear search"]').click();
    await settleTwice(fixture);

    expect(url()).toBe('/');
    expect(query<HTMLInputElement>(fixture, '#ticket-search').value).toBe('');
    expect(document.activeElement?.id).toBe('ticket-search');

    await search(fixture, 'printer');
    const escape = new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true });
    query(fixture, '#ticket-search').dispatchEvent(escape);
    await settleTwice(fixture);

    expect(escape.defaultPrevented).toBe(true);
    expect(url()).toBe('/');
    expect(query<HTMLInputElement>(fixture, '#ticket-search').value).toBe('');
  });

  it('pages through 25 tickets at a time with the total', async () => {
    const first = Array.from({ length: 25 }, (_, i) => summary({ id: `t-${i}` }));
    list.mockResolvedValue(pageOf(first, { totalItems: 40 }));
    const fixture = await render(agentOrg);

    expect(pages(fixture)).toBe('1–25 of 40');
    expect(query<HTMLButtonElement>(fixture, '[aria-label="Previous page"]').disabled).toBe(true);

    list.mockResolvedValue(pageOf(first.slice(0, 15), { page: 1, totalItems: 40 }));
    query<HTMLButtonElement>(fixture, '[aria-label="Next page"]').click();
    await settleTwice(fixture);

    expect(url()).toBe('/?page=2');
    expect(lastQuery()).toEqual({ ...OPEN, page: 1 });
    expect(pages(fixture)).toBe('26–40 of 40');
    expect(query<HTMLButtonElement>(fixture, '[aria-label="Next page"]').disabled).toBe(true);
    expect(query(fixture, 'p[role=status]').textContent).toBe('40 tickets, showing 26 to 40');
  });

  it('moves a page past the end to the last page', async () => {
    list
      .mockResolvedValueOnce(pageOf([], { page: 8, totalItems: 30 }))
      .mockResolvedValue(pageOf([summary()], { page: 1, totalItems: 30 }));

    const fixture = await render(agentOrg, '/?page=9');
    await settleTwice(fixture);

    expect(url()).toBe('/?page=2');
    expect(lastQuery()).toEqual({ ...OPEN, page: 1 });
    expect(rows(fixture).length).toBe(1);
  });

  it('keeps the current page on screen, dimmed, while the next one loads', async () => {
    list.mockResolvedValue(pageOf([summary()]));
    const fixture = await render(agentOrg);
    list.mockReturnValue(new Promise(() => undefined));

    await choose(fixture, '#ticket-status-filter', 'All');

    expect(rows(fixture).length).toBe(1);
    expect(query(fixture, '.vd-table-wrap').getAttribute('aria-busy')).toBe('true');
  });

  it('says when nothing matches and clears the filters', async () => {
    list.mockResolvedValue(pageOf([]));
    const fixture = await render(agentOrg, '/?q=zzz&assignee=ME');

    expect(textOf(fixture)).toContain('Nothing matches these filters');
    expect(textOf(fixture)).toContain('No tickets match: open, assigned to me, and “zzz”.');

    query<HTMLButtonElement>(fixture, '.vd-empty button').click();
    await settle(fixture);

    expect(url()).toBe('/');
  });

  it('tells the staff when no ticket is open and offers all of them', async () => {
    list.mockResolvedValue(pageOf([]));
    const fixture = await render(agentOrg);

    expect(textOf(fixture)).toContain('No open tickets');
    query<HTMLButtonElement>(fixture, '.vd-empty button').click();
    await settle(fixture);

    expect(url()).toBe('/?status=ALL');
  });

  it('opens a ticket when the row is clicked', async () => {
    list.mockResolvedValue(pageOf([summary()]));
    const fixture = await render(agentOrg);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    query<HTMLTableCellElement>(fixture, 'tbody td:nth-child(3)').click();

    expect(navigate).toHaveBeenCalledWith(['/o', 'org-1', 'tickets', 't-1']);
  });

  it('puts the focus in the search with the / key', async () => {
    list.mockResolvedValue(pageOf([summary()]));
    await render(agentOrg);

    document.body.dispatchEvent(new KeyboardEvent('keydown', { key: '/', bubbles: true }));

    expect(document.activeElement?.id).toBe('ticket-search');
  });

  it('invites a customer without requests to open one', async () => {
    list.mockResolvedValue(pageOf([]));

    const fixture = await render(customerOrg);

    expect(textOf(fixture)).toContain('No requests yet');
    expect(query(fixture, '.vd-empty a').textContent).toContain('New request');
    expect(element(fixture).querySelector('table')).toBeNull();
  });

  it('says the server is unreachable and tries again on request', async () => {
    list.mockRejectedValueOnce(httpError(0)).mockResolvedValue(pageOf([summary()]));

    const fixture = await render(agentOrg);
    expect(query(fixture, '[role=alert]').textContent).toContain("We couldn't reach VernuDesk");

    query<HTMLButtonElement>(fixture, '.retry button').click();
    await settle(fixture);

    expect(list).toHaveBeenCalledTimes(2);
    expect(rows(fixture).length).toBe(1);
  });

  it('keeps the table shape while loading', async () => {
    list.mockReturnValue(new Promise(() => undefined));

    const fixture = await render(agentOrg);

    expect(query(fixture, '[aria-busy=true] [role=status]').textContent).toContain(
      'Loading tickets',
    );
  });
});
