import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { httpError, query, settle, textOf } from '../../testing/dom';
import { AccountOrganization } from '../organizations/organizations.service';
import { ActiveOrganization } from '../shell/active-organization';
import { TicketsPage } from './tickets.page';
import { TicketSummary, TicketsService } from './tickets.service';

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

describe('TicketsPage', () => {
  const agentOrg: AccountOrganization = { id: 'org-1', slug: 'demo', name: 'Demo Support', role: 'AGENT' };
  const customerOrg: AccountOrganization = { ...agentOrg, role: 'CUSTOMER' };
  let list: ReturnType<typeof vi.fn>;

  async function render(organization: AccountOrganization) {
    TestBed.configureTestingModule({
      imports: [TicketsPage],
      providers: [provideRouter([]), ActiveOrganization, { provide: TicketsService, useValue: { list } }],
    });
    TestBed.inject(ActiveOrganization).set(organization);
    const fixture = TestBed.createComponent(TicketsPage);
    await settle(fixture);
    return fixture;
  }

  const headers = (fixture: Awaited<ReturnType<typeof render>>) =>
    [...(fixture.nativeElement as HTMLElement).querySelectorAll('th')].map((cell) => cell.textContent?.trim());

  beforeEach(() => {
    list = vi.fn();
  });

  it('shows the staff the whole inbox with requester, priority and assignee', async () => {
    list.mockResolvedValue([
      summary(),
      summary({ id: 't-2', subject: 'Invoice missing', status: 'IN_PROGRESS', assigneeMembershipId: 'm-a', assigneeName: 'Sam Okafor' }),
    ]);

    const fixture = await render(agentOrg);

    expect(list).toHaveBeenCalledWith('org-1');
    expect(query(fixture, 'h1').textContent).toContain('Inbox');
    expect(query(fixture, '.vd-count').textContent?.trim()).toBe('2 tickets');
    expect(headers(fixture)).toEqual(['Subject', 'Requester', 'Status', 'Priority', 'Assignee', 'Updated']);
    const rows = (fixture.nativeElement as HTMLElement).querySelectorAll('tbody tr');
    expect(rows[0].textContent).toContain('Maya Chen');
    expect(rows[0].textContent).toContain('High');
    expect(rows[0].textContent).toContain('Unassigned');
    expect(rows[1].textContent).toContain('In progress');
    expect(rows[1].textContent).toContain('Sam Okafor');
    expect(query(fixture, 'tbody a').getAttribute('href')).toBe('/t-1');
  });

  it('shows a customer only the columns of their own requests', async () => {
    list.mockResolvedValue([summary()]);

    const fixture = await render(customerOrg);

    expect(query(fixture, 'h1').textContent).toContain('My requests');
    expect(headers(fixture)).toEqual(['Subject', 'Status', 'Updated']);
    expect(textOf(fixture)).not.toContain('Maya Chen');
  });

  it('opens a ticket when the row is clicked', async () => {
    list.mockResolvedValue([summary()]);
    const fixture = await render(agentOrg);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    query<HTMLTableCellElement>(fixture, 'tbody td:nth-child(3)').click();

    expect(navigate).toHaveBeenCalledWith(['/o', 'org-1', 'tickets', 't-1']);
  });

  it('invites a customer without requests to open one', async () => {
    list.mockResolvedValue([]);

    const fixture = await render(customerOrg);

    expect(textOf(fixture)).toContain('No requests yet');
    expect(query(fixture, '.vd-empty a').textContent).toContain('New request');
    expect((fixture.nativeElement as HTMLElement).querySelector('table')).toBeNull();
  });

  it('says the server is unreachable and tries again on request', async () => {
    list.mockRejectedValueOnce(httpError(0)).mockResolvedValue([summary()]);

    const fixture = await render(agentOrg);
    expect(query(fixture, '[role=alert]').textContent).toContain("We couldn't reach VernuDesk");

    query<HTMLButtonElement>(fixture, '.retry button').click();
    await settle(fixture);

    expect(list).toHaveBeenCalledTimes(2);
    expect((fixture.nativeElement as HTMLElement).querySelectorAll('tbody tr').length).toBe(1);
  });

  it('keeps the table shape while loading', async () => {
    list.mockReturnValue(new Promise(() => undefined));

    const fixture = await render(agentOrg);

    expect(query(fixture, '[aria-busy=true] [role=status]').textContent).toContain('Loading tickets');
  });
});
