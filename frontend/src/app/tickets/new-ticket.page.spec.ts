import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { httpError, query, settle, submit, textOf, typeInto } from '../../testing/dom';
import { AccountOrganization } from '../organizations/organizations.service';
import { ActiveOrganization } from '../shell/active-organization';
import { ShellCrumb } from '../shell/shell-crumb';
import { NewTicketPage } from './new-ticket.page';
import { TicketsService } from './tickets.service';

describe('NewTicketPage', () => {
  const agentOrg: AccountOrganization = { id: 'org-1', slug: 'demo', name: 'Demo Support', role: 'AGENT' };
  const customerOrg: AccountOrganization = { ...agentOrg, role: 'CUSTOMER' };
  let create: ReturnType<typeof vi.fn>;
  let upload: ReturnType<typeof vi.fn>;
  let navigate: ReturnType<typeof vi.spyOn>;

  async function render(organization: AccountOrganization) {
    TestBed.configureTestingModule({
      imports: [NewTicketPage],
      providers: [provideRouter([]), ActiveOrganization, ShellCrumb, { provide: TicketsService, useValue: { create, upload } }],
    });
    TestBed.inject(ActiveOrganization).set(organization);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(NewTicketPage);
    await settle(fixture);
    return fixture;
  }

  async function fill(fixture: Awaited<ReturnType<typeof render>>) {
    typeInto(fixture, '#ticket-subject', '  Printer offline ');
    typeInto(fixture, '#ticket-description', 'It stopped this morning.');
    await settle(fixture);
  }

  function chooseFiles(fixture: Awaited<ReturnType<typeof render>>, files: File[]) {
    const input = query<HTMLInputElement>(fixture, 'input[type=file]');
    Object.defineProperty(input, 'files', { value: files, configurable: true });
    input.dispatchEvent(new Event('change'));
  }

  beforeEach(() => {
    create = vi.fn().mockResolvedValue({ id: 't-9' });
    upload = vi.fn().mockResolvedValue([]);
  });

  it('lists every missing field, moves focus to the list and sends nothing', async () => {
    const fixture = await render(agentOrg);

    submit(fixture);
    await settle(fixture);

    const summary = query(fixture, '#new-ticket-errors');
    expect(summary.textContent).toContain('Enter a subject.');
    expect(summary.textContent).toContain('Describe the problem.');
    expect(document.activeElement).toBe(summary);
    expect(query(fixture, '#ticket-subject').getAttribute('aria-invalid')).toBe('true');
    expect(query(fixture, '#ticket-subject').getAttribute('aria-describedby')).toContain('ticket-subject-error');
    expect(create).not.toHaveBeenCalled();
  });

  it('asks before leaving the page only once something was written', async () => {
    const fixture = await render(customerOrg);
    const untouched = new Event('beforeunload', { cancelable: true });
    window.dispatchEvent(untouched);
    expect(untouched.defaultPrevented).toBe(false);

    typeInto(fixture, '#ticket-subject', 'Printer');
    await settle(fixture);
    const written = new Event('beforeunload', { cancelable: true });
    window.dispatchEvent(written);
    expect(written.defaultPrevented).toBe(true);
  });

  it('treats a subject of spaces as missing', async () => {
    const fixture = await render(agentOrg);
    typeInto(fixture, '#ticket-subject', '   ');
    typeInto(fixture, '#ticket-description', 'Body');

    submit(fixture);
    await settle(fixture);

    expect(query(fixture, '#new-ticket-errors').textContent).toContain('Enter a subject.');
    expect(create).not.toHaveBeenCalled();
  });

  it('lets the staff choose the priority and opens the new ticket', async () => {
    const fixture = await render(agentOrg);
    await fill(fixture);
    expect(query<HTMLInputElement>(fixture, 'input[type=radio]:checked').value).toBe('MEDIUM');
    query<HTMLInputElement>(fixture, 'input[type=radio][value=HIGH]').click();

    submit(fixture);
    await settle(fixture);

    expect(create).toHaveBeenCalledWith('org-1', { subject: 'Printer offline', description: 'It stopped this morning.', priority: 'HIGH' });
    expect(navigate).toHaveBeenCalledWith(['/o', 'org-1', 'tickets', 't-9'], { state: { notice: 'Ticket created.' } });
    expect(upload).not.toHaveBeenCalled();
  });

  it("doesn't offer or send a priority for a customer (VD-040)", async () => {
    const fixture = await render(customerOrg);
    expect(query(fixture, 'h1').textContent).toContain('New request');
    expect((fixture.nativeElement as HTMLElement).querySelector('input[type=radio]')).toBeNull();
    await fill(fixture);

    submit(fixture);
    await settle(fixture);

    expect(create).toHaveBeenCalledWith('org-1', { subject: 'Printer offline', description: 'It stopped this morning.' });
  });

  it('uploads the chosen files to the new ticket, after refusing the wrong ones', async () => {
    const fixture = await render(customerOrg);
    await fill(fixture);
    const pdf = new File(['%PDF'], 'invoice.pdf');
    chooseFiles(fixture, [pdf, new File(['x'], 'tool.exe')]);
    await settle(fixture);

    expect(textOf(fixture)).toContain('invoice.pdf');
    expect(query(fixture, '.vd-file-errors').textContent).toContain("tool.exe: this type of file isn't allowed.");

    submit(fixture);
    await settle(fixture);

    expect(upload).toHaveBeenCalledWith('org-1', 't-9', [pdf]);
    expect(navigate).toHaveBeenCalledWith(['/o', 'org-1', 'tickets', 't-9'], { state: { notice: 'Request created.' } });
  });

  it('still opens the ticket when its files are refused, and says so there', async () => {
    upload.mockRejectedValue(httpError(400, 'invoice.pdf is not a PDF.'));
    const fixture = await render(customerOrg);
    await fill(fixture);
    chooseFiles(fixture, [new File(['x'], 'invoice.pdf')]);

    submit(fixture);
    await settle(fixture);

    expect(navigate).toHaveBeenCalledWith(['/o', 'org-1', 'tickets', 't-9'], {
      state: {
        notice: 'Request created.',
        uploadError: 'The request was created, but the files were not attached: invoice.pdf is not a PDF. Attach them to a reply.',
      },
    });
  });

  it("shows the server's answer when it refuses the ticket", async () => {
    create.mockRejectedValue(httpError(403, 'Only staff can set the priority.'));
    const fixture = await render(agentOrg);
    await fill(fixture);

    submit(fixture);
    await settle(fixture);

    expect(query(fixture, '.vd-alert').textContent).toContain('Only staff can set the priority.');
    expect(navigate).not.toHaveBeenCalled();
  });

  it('names the page in the top bar', async () => {
    await render(agentOrg);

    expect(TestBed.inject(ShellCrumb).detail()).toBe('New ticket');
  });
});
