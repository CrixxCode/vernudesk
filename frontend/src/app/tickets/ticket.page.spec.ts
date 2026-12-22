import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { httpError, query, settle, textOf } from '../../testing/dom';
import { AuthService } from '../auth/auth.service';
import { AccountOrganization, OrganizationsService } from '../organizations/organizations.service';
import { ActiveOrganization } from '../shell/active-organization';
import { ShellCrumb } from '../shell/shell-crumb';
import { TicketPage } from './ticket.page';
import { TicketComment, TicketDetails, TicketsService } from './tickets.service';

function details(overrides: Partial<TicketDetails> = {}): TicketDetails {
  return {
    id: 't-1',
    subject: 'Printer offline',
    description: 'It stopped this morning.',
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

function comment(overrides: Partial<TicketComment> = {}): TicketComment {
  return {
    id: 'c-1',
    ticketId: 't-1',
    authorMembershipId: 'm-agent',
    authorName: 'Ana Agent',
    visibility: 'PUBLIC',
    body: 'Looking into it.',
    createdAt: '2026-12-21T09:20:00Z',
    ...overrides,
  };
}

describe('TicketPage', () => {
  const agentOrg: AccountOrganization = { id: 'org-1', slug: 'demo', name: 'Demo Support', role: 'AGENT' };
  const customerOrg: AccountOrganization = { ...agentOrg, role: 'CUSTOMER' };
  let api: Record<string, ReturnType<typeof vi.fn>>;
  let members: ReturnType<typeof vi.fn>;
  let fixture: ComponentFixture<TicketPage>;

  async function render(organization: AccountOrganization, accountId = 'u-agent') {
    TestBed.configureTestingModule({
      imports: [TicketPage],
      providers: [
        provideRouter([]),
        ActiveOrganization,
        ShellCrumb,
        { provide: TicketsService, useValue: { ...api, contentUrl: (o: string, t: string, a: string) => `/files/${o}/${t}/${a}` } },
        { provide: OrganizationsService, useValue: { members } },
        { provide: AuthService, useValue: { account: signal({ id: accountId, email: 'a@demo.test', displayName: 'Ana Agent' }) } },
      ],
    });
    TestBed.inject(ActiveOrganization).set(organization);
    fixture = TestBed.createComponent(TicketPage);
    fixture.componentRef.setInput('ticketId', 't-1');
    await settle(fixture);
    return fixture;
  }

  const element = () => fixture.nativeElement as HTMLElement;
  const buttons = () => [...element().querySelectorAll<HTMLButtonElement>('.transitions button')].map((button) => button.textContent?.trim());
  /** The labels of a select's list, opened with a click. */
  const openOptions = async (selector: string) => {
    query<HTMLElement>(fixture, selector).click();
    await settle(fixture);
    return [...document.querySelectorAll<HTMLElement>('[role=option]')];
  };
  const select = async (selector: string, label: string) => {
    const option = (await openOptions(selector)).find((item) => item.textContent?.trim() === label);
    if (!option) {
      throw new Error(`No option "${label}" in ${selector}`);
    }
    option.click();
    await settle(fixture);
  };
  const write = (text: string) => {
    const area = query<HTMLTextAreaElement>(fixture, '#compose-body');
    area.value = text;
    area.dispatchEvent(new Event('input'));
  };
  const send = () => query<HTMLFormElement>(fixture, 'vd-ticket-composer form').dispatchEvent(new Event('submit'));

  beforeEach(() => {
    api = {
      get: vi.fn().mockResolvedValue(details()),
      comments: vi.fn().mockResolvedValue([]),
      attachments: vi.fn().mockResolvedValue([]),
      changeStatus: vi.fn(),
      assign: vi.fn(),
      unassign: vi.fn(),
      changePriority: vi.fn(),
      comment: vi.fn(),
      upload: vi.fn().mockResolvedValue([]),
    };
    members = vi.fn().mockResolvedValue([
      { membershipId: 'm-agent', userId: 'u-agent', displayName: 'Ana Agent', role: 'AGENT' },
      { membershipId: 'm-owner', userId: 'u-owner', displayName: 'Olivia Owner', role: 'OWNER' },
      { membershipId: 'm-customer', userId: 'u-customer', displayName: 'Maya Chen', role: 'CUSTOMER' },
    ]);
  });

  describe('for the staff', () => {
    it('shows the ticket, its conversation, its files and names it in the top bar', async () => {
      api['comments'].mockResolvedValue([comment(), comment({ id: 'c-2', visibility: 'INTERNAL', body: 'Check the driver.' })]);
      api['attachments'].mockResolvedValue([
        { id: 'a-1', ticketId: 't-1', commentId: null, filename: 'error.png', sizeBytes: 2048 },
        { id: 'a-2', ticketId: 't-1', commentId: 'c-2', filename: 'driver.log', sizeBytes: 100 },
      ]);

      await render(agentOrg);

      expect(api['get']).toHaveBeenCalledWith('org-1', 't-1');
      expect(query(fixture, 'h1').textContent).toContain('Printer offline');
      expect(textOf(fixture)).toContain('It stopped this morning.');
      expect(textOf(fixture)).toContain('2 replies');
      const posts = element().querySelectorAll('.vd-post');
      expect(posts[2].classList).toContain('is-internal');
      expect(posts[2].textContent).toContain('Internal note');
      expect(posts[0].querySelector('a.vd-file')?.getAttribute('href')).toBe('/files/org-1/t-1/a-1');
      expect(posts[2].querySelector('a.vd-file')?.textContent).toContain('driver.log');
      expect(TestBed.inject(ShellCrumb).detail()).toBe('Printer offline');
    });

    it('addresses the reply to the requester, or to everyone when the requester is the account itself', async () => {
      await render(agentOrg);
      expect(query<HTMLTextAreaElement>(fixture, '#compose-body').placeholder).toBe('Reply to Maya Chen…');
      expect(query(fixture, '#compose-hint').textContent).toContain('Maya Chen will see this reply.');

      TestBed.resetTestingModule();
      api['get'].mockResolvedValue(details({ requesterMembershipId: 'm-agent', requesterName: 'Ana Agent' }));
      await render(agentOrg);
      expect(query<HTMLTextAreaElement>(fixture, '#compose-body').placeholder).toBe('Write a reply…');
      expect(textOf(fixture)).toContain('Public reply');
      expect(query(fixture, '#compose-hint').textContent).toContain('Everyone who works on this ticket will see this reply.');
    });

    it('asks before leaving the page while a reply is half written', async () => {
      await render(agentOrg);
      write('Half a thought');
      await settle(fixture);
      const leaving = new Event('beforeunload', { cancelable: true });
      window.dispatchEvent(leaving);
      expect(leaving.defaultPrevented).toBe(true);
    });

    it('offers only the allowed steps and moves the ticket along', async () => {
      api['changeStatus'].mockResolvedValue(details({ status: 'IN_PROGRESS' }));
      await render(agentOrg);
      expect(buttons()).toEqual(['Start work', 'Resolve']);

      element().querySelector<HTMLButtonElement>('#transition-IN_PROGRESS')!.click();
      await settle(fixture);

      expect(api['changeStatus']).toHaveBeenCalledWith('org-1', 't-1', 'IN_PROGRESS');
      expect(buttons()).toEqual(['Resolve']);
      expect(query(fixture, '[role=status]').textContent).toContain('Status changed to In progress.');
    });

    it('asks before closing, can be cancelled, and then allows internal notes only', async () => {
      api['get'].mockResolvedValue(details({ status: 'RESOLVED' }));
      api['changeStatus'].mockResolvedValue(details({ status: 'CLOSED' }));
      await render(agentOrg);
      expect(buttons()).toEqual(['Reopen', 'Close ticket']);

      query<HTMLButtonElement>(fixture, '#transition-CLOSED').click();
      await settle(fixture);
      expect(query(fixture, '#close-confirm-panel').textContent).toContain("It can't be reopened");
      expect(api['changeStatus']).not.toHaveBeenCalled();
      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
      await settle(fixture);
      expect(element().querySelector('#close-confirm-panel')).toBeNull();

      query<HTMLButtonElement>(fixture, '#transition-CLOSED').click();
      await settle(fixture);
      query<HTMLButtonElement>(fixture, '#close-confirm').click();
      await settle(fixture);

      expect(api['changeStatus']).toHaveBeenCalledWith('org-1', 't-1', 'CLOSED');
      expect(textOf(fixture)).toContain("Closed. Its status, assignee and priority can't change.");
      expect(query(fixture, '#ticket-assignee').getAttribute('aria-disabled')).toBe('true');
      expect(query(fixture, '#ticket-priority').getAttribute('aria-disabled')).toBe('true');
      expect(await openOptions('#ticket-assignee')).toEqual([]);
      const [reply, note] = element().querySelectorAll<HTMLButtonElement>('.composer__tabs button');
      expect(reply.getAttribute('aria-disabled')).toBe('true');
      reply.click();
      await settle(fixture);
      expect(note.getAttribute('aria-pressed')).toBe('true');
      expect(textOf(fixture)).toContain('This ticket is closed. You can still add internal notes.');
    });

    it('assigns to the active staff only, to the account itself, and unassigns', async () => {
      api['assign'].mockResolvedValueOnce(details({ assigneeMembershipId: 'm-owner', assigneeName: 'Olivia Owner' }));
      await render(agentOrg);

      const trigger = query(fixture, '#ticket-assignee');
      expect(trigger.getAttribute('role')).toBe('combobox');
      expect(trigger.textContent?.trim()).toBe('Unassigned');
      const listed = await openOptions('#ticket-assignee');
      expect(listed.map((option) => option.textContent?.trim())).toEqual(['Unassigned', 'Ana Agent (you)', 'Olivia Owner']);
      expect(trigger.getAttribute('aria-expanded')).toBe('true');
      expect(document.querySelector('[role=option][aria-selected=true]')?.textContent?.trim()).toBe('Unassigned');

      listed[2].click();
      await settle(fixture);
      await settle(fixture);
      expect(api['assign']).toHaveBeenCalledWith('org-1', 't-1', 'm-owner');
      expect(query(fixture, '[role=status]').textContent).toContain('Assigned to Olivia Owner.');
      expect(trigger.getAttribute('aria-expanded')).toBe('false');
      expect(trigger.textContent?.trim()).toBe('Olivia Owner');
      expect(document.activeElement).toBe(trigger);

      api['assign'].mockResolvedValueOnce(details({ assigneeMembershipId: 'm-agent', assigneeName: 'Ana Agent' }));
      query<HTMLButtonElement>(fixture, '.assign-me').click();
      await settle(fixture);
      expect(api['assign']).toHaveBeenLastCalledWith('org-1', 't-1', 'm-agent');
      expect(element().querySelector('.assign-me')).toBeNull();

      api['unassign'].mockResolvedValue(details());
      await select('#ticket-assignee', 'Unassigned');
      await settle(fixture);
      expect(api['unassign']).toHaveBeenCalledWith('org-1', 't-1');
    });

    it('chooses the priority from the keyboard and closes the list with Escape', async () => {
      api['changePriority'].mockResolvedValue(details({ priority: 'MEDIUM' }));
      await render(agentOrg);
      const trigger = query(fixture, '#ticket-priority');
      const press = async (key: string) => {
        trigger.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true }));
        await settle(fixture);
      };
      trigger.focus();

      await press('ArrowDown');
      expect(trigger.getAttribute('aria-expanded')).toBe('true');
      await press('Escape');
      expect(trigger.getAttribute('aria-expanded')).toBe('false');
      expect(api['changePriority']).not.toHaveBeenCalled();

      await press('Enter');
      const active = () => document.getElementById(trigger.getAttribute('aria-activedescendant') ?? '')?.textContent?.trim();
      // The list opens on the current priority.
      expect(active()).toBe('High');
      await press('ArrowUp');
      expect(active()).toBe('Medium');
      await press('Enter');

      expect(api['changePriority']).toHaveBeenCalledWith('org-1', 't-1', 'MEDIUM');
      expect(trigger.getAttribute('aria-expanded')).toBe('false');
      expect(document.activeElement).toBe(trigger);
    });

    it('changes the priority', async () => {
      api['changePriority'].mockResolvedValue(details({ priority: 'LOW' }));
      await render(agentOrg);

      await select('#ticket-priority', 'Low');
      await settle(fixture);

      expect(api['changePriority']).toHaveBeenCalledWith('org-1', 't-1', 'LOW');
      expect(query(fixture, '.head__meta').textContent).toContain('Low');
    });

    it('moves between the message types with the arrow keys, with one tab stop', async () => {
      await render(agentOrg);

      const [reply, note] = element().querySelectorAll<HTMLButtonElement>('.composer__tabs button');
      expect(query(fixture, '.composer__tabs').getAttribute('role')).toBe('toolbar');
      expect([reply.tabIndex, note.tabIndex]).toEqual([0, -1]);
      reply.focus();
      reply.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true }));
      await settle(fixture);
      expect(document.activeElement).toBe(note);
      expect([reply.tabIndex, note.tabIndex]).toEqual([-1, 0]);
      note.click();
      await settle(fixture);
      expect(note.getAttribute('aria-pressed')).toBe('true');
      expect(reply.getAttribute('aria-pressed')).toBe('false');
    });

    it('adds an internal note with its files', async () => {
      api['comment'].mockResolvedValue(comment({ id: 'c-9', visibility: 'INTERNAL', body: 'Driver issue.' }));
      api['upload'].mockResolvedValue([{ id: 'a-9', ticketId: 't-1', commentId: 'c-9', filename: 'trace.txt', sizeBytes: 10 }]);
      await render(agentOrg);

      element().querySelectorAll<HTMLButtonElement>('.composer__tabs button')[1].click();
      await settle(fixture);
      expect(query(fixture, '.composer').classList).toContain('is-internal');
      const input = query<HTMLInputElement>(fixture, 'vd-ticket-composer input[type=file]');
      const trace = new File(['x'], 'trace.txt');
      Object.defineProperty(input, 'files', { value: [trace], configurable: true });
      input.dispatchEvent(new Event('change'));
      write('  Driver issue. ');
      send();
      await settle(fixture);

      expect(api['comment']).toHaveBeenCalledWith('org-1', 't-1', 'Driver issue.', 'INTERNAL');
      expect(api['upload']).toHaveBeenCalledWith('org-1', 't-1', [trace], 'c-9');
      expect(element().querySelector('.vd-post.is-new')?.textContent).toContain('trace.txt');
      expect(query<HTMLTextAreaElement>(fixture, '#compose-body').value).toBe('');
      expect(query(fixture, '[role=status]').textContent).toContain('Internal note added.');
    });

    it('refuses an empty reply without calling the server', async () => {
      await render(agentOrg);

      write('   ');
      send();
      await settle(fixture);

      expect(query(fixture, '#compose-error').textContent).toContain('Write a reply before sending it.');
      expect(query(fixture, '#compose-body').getAttribute('aria-invalid')).toBe('true');
      expect(api['comment']).not.toHaveBeenCalled();
    });

    it("shows the server's refusal and reads the ticket again", async () => {
      api['changeStatus'].mockRejectedValue(httpError(409, 'The ticket cannot move from RESOLVED to RESOLVED.'));
      api['get'].mockResolvedValueOnce(details()).mockResolvedValue(details({ status: 'RESOLVED' }));
      await render(agentOrg);

      query<HTMLButtonElement>(fixture, '#transition-RESOLVED').click();
      await settle(fixture);

      expect(query(fixture, '[role=alert]').textContent).toContain('The ticket cannot move from RESOLVED to RESOLVED.');
      expect(api['get']).toHaveBeenCalledTimes(2);
      expect(buttons()).toEqual(['Reopen', 'Close ticket']);
    });
  });

  describe('for a customer', () => {
    it('shows the request without staff controls or internal notes', async () => {
      api['get'].mockResolvedValue(details({ assigneeMembershipId: 'm-agent', assigneeName: 'Ana Agent' }));
      api['comments'].mockResolvedValue([comment()]);

      await render(customerOrg, 'u-customer');

      expect(element().querySelector('#ticket-assignee')).toBeNull();
      expect(element().querySelector('#ticket-priority')).toBeNull();
      expect(element().querySelector('.transitions')).toBeNull();
      expect(element().querySelector('.composer__tabs')).toBeNull();
      expect(members).not.toHaveBeenCalled();
      expect(textOf(fixture)).toContain('Handled by');
      expect(textOf(fixture)).toContain('Support team');
      expect(textOf(fixture)).toContain('The support team will see your reply.');
    });

    it('replies publicly', async () => {
      api['comment'].mockResolvedValue(comment({ id: 'c-3', authorMembershipId: 'm-customer', authorName: 'Maya Chen', body: 'Thanks' }));
      await render(customerOrg, 'u-customer');

      write('Thanks');
      send();
      await settle(fixture);

      expect(api['comment']).toHaveBeenCalledWith('org-1', 't-1', 'Thanks', 'PUBLIC');
      expect(element().querySelector('.vd-post.is-new')?.textContent).toContain('You');
    });

    it('points to a new request when the request is closed', async () => {
      api['get'].mockResolvedValue(details({ status: 'CLOSED' }));

      await render(customerOrg, 'u-customer');

      expect(element().querySelector('vd-ticket-composer')).toBeNull();
      expect(query(fixture, '.vd-closed-note').textContent).toContain('This request is closed.');
      expect(query(fixture, '.vd-closed-note a').textContent).toContain('New request');
    });
  });

  it("says the ticket isn't available when the server answers 404, as for another customer's ticket", async () => {
    api['get'].mockRejectedValue(httpError(404));

    await render(customerOrg, 'u-customer');

    expect(query(fixture, 'h1').textContent).toContain("This ticket isn't available");
    expect(element().querySelector('vd-ticket-composer')).toBeNull();
  });

  it('says the server is unreachable and tries again on request', async () => {
    api['get'].mockRejectedValueOnce(httpError(0)).mockResolvedValue(details());

    await render(agentOrg);
    expect(query(fixture, '[role=alert]').textContent).toContain("We couldn't reach VernuDesk");

    query<HTMLButtonElement>(fixture, '.retry button').click();
    await settle(fixture);

    expect(query(fixture, 'h1').textContent).toContain('Printer offline');
  });
});
