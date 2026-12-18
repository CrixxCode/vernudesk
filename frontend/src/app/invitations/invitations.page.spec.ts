import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { httpError, query, settle, submit, textOf, typeInto } from '../../testing/dom';
import { AccountOrganization, OrganizationRole } from '../organizations/organizations.service';
import { ActiveOrganization } from '../shell/active-organization';
import { InvitationsPage } from './invitations.page';
import { InvitationSummary, OrganizationInvitationsService } from './organization-invitations.service';

describe('InvitationsPage', () => {
  let list: ReturnType<typeof vi.fn>;
  let issue: ReturnType<typeof vi.fn>;
  let revoke: ReturnType<typeof vi.fn>;

  const pending = (id: string, email: string, role: OrganizationRole): InvitationSummary => ({
    id,
    email,
    role,
    status: 'PENDING',
    expiresAt: '2026-12-25T10:00:00Z',
    createdAt: '2026-12-18T10:00:00Z',
  });

  async function render(role: OrganizationRole) {
    TestBed.configureTestingModule({
      imports: [InvitationsPage],
      providers: [
        provideRouter([]),
        ActiveOrganization,
        { provide: OrganizationInvitationsService, useValue: { list, issue, revoke } },
      ],
    });
    const organization: AccountOrganization = { id: 'org-1', slug: 'demo', name: 'Demo Support', role };
    TestBed.inject(ActiveOrganization).set(organization);
    const fixture = TestBed.createComponent(InvitationsPage);
    await settle(fixture);
    return fixture;
  }

  const host = (fixture: { nativeElement: unknown }) => fixture.nativeElement as HTMLElement;

  function buttonNamed(fixture: { nativeElement: unknown }, name: string): HTMLButtonElement {
    const button = [...host(fixture).querySelectorAll<HTMLButtonElement>('button')].find(
      (candidate) => candidate.textContent?.trim() === name || candidate.getAttribute('aria-label') === name,
    );
    if (!button) {
      throw new Error(`No button named ${name}`);
    }
    return button;
  }

  beforeEach(() => {
    list = vi.fn().mockResolvedValue([]);
    issue = vi.fn();
    revoke = vi.fn().mockResolvedValue(undefined);
  });

  it('lists pending and expired invitations', async () => {
    list.mockResolvedValue([
      pending('i-1', 'new.agent@example.test', 'AGENT'),
      { ...pending('i-2', 'late@example.test', 'CUSTOMER'), status: 'EXPIRED' },
    ]);

    const fixture = await render('ADMIN');

    expect(list).toHaveBeenCalledWith('org-1');
    const rows = host(fixture).querySelectorAll('tbody tr');
    expect(rows.length).toBe(2);
    expect(rows[0].textContent).toContain('new.agent@example.test');
    expect(rows[0].textContent).toContain('Pending');
    expect(rows[1].textContent).toContain('Expired');
    expect(rows[1].textContent).not.toContain('Revoke');
  });

  it('shows an empty state when nothing is pending', async () => {
    const fixture = await render('OWNER');

    expect(textOf(fixture)).toContain('No pending invitations');
  });

  it("explains when the role can't see invitations (403 from the server)", async () => {
    list.mockRejectedValue(httpError(403));

    const fixture = await render('AGENT');

    expect(textOf(fixture)).toContain('Invitations are managed by owners and admins');
    expect(fixture.nativeElement.querySelector('#invite-open')).toBeNull();
  });

  it('offers the Admin role only to roles that manage admins', async () => {
    let fixture = await render('OWNER');
    buttonNamed(fixture, 'Invite').click();
    await settle(fixture);
    const optionsOf = () =>
      [...host(fixture).querySelectorAll<HTMLOptionElement>('#invite-role option')].map((option) => option.value);
    expect(optionsOf()).toEqual(['ADMIN', 'AGENT', 'CUSTOMER']);

    TestBed.resetTestingModule();
    fixture = await render('ADMIN');
    buttonNamed(fixture, 'Invite').click();
    await settle(fixture);
    expect(optionsOf()).toEqual(['AGENT', 'CUSTOMER']);
  });

  it('validates the email before calling the server', async () => {
    const fixture = await render('ADMIN');
    buttonNamed(fixture, 'Invite').click();
    await settle(fixture);

    typeInto(fixture, '#invite-email', 'not-an-email');
    submit(fixture, '#invite-form');
    await settle(fixture);

    expect(textOf(fixture)).toContain('Enter a valid email address.');
    expect(issue).not.toHaveBeenCalled();
  });

  it('issues an invitation and shows its link once', async () => {
    const created = pending('i-9', 'new.agent@example.test', 'AGENT');
    issue.mockResolvedValue({
      invitation: created,
      token: 'secret-token',
      acceptUrl: 'http://localhost:4200/invitations/accept#organization=org-1&token=secret-token',
    });
    const fixture = await render('ADMIN');
    buttonNamed(fixture, 'Invite').click();
    await settle(fixture);
    list.mockResolvedValue([created]);

    typeInto(fixture, '#invite-email', '  new.agent@example.test ');
    submit(fixture, '#invite-form');
    await settle(fixture);

    expect(issue).toHaveBeenCalledWith('org-1', 'new.agent@example.test', 'AGENT');
    expect(query<HTMLInputElement>(fixture, '#issued-url').value).toContain('token=secret-token');
    expect(textOf(fixture)).toContain('is shown only now');
    expect(host(fixture).querySelector('#invite-form')).toBeNull();
    expect(host(fixture).querySelectorAll('tbody tr').length).toBe(1);

    buttonNamed(fixture, 'Dismiss link').click();
    await settle(fixture);
    expect(host(fixture).querySelector('#issued-url')).toBeNull();
  });

  it('copies the link to the clipboard', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    issue.mockResolvedValue({
      invitation: pending('i-9', 'c@example.test', 'CUSTOMER'),
      token: 't',
      acceptUrl: 'http://localhost:4200/invitations/accept#organization=org-1&token=t',
    });
    const fixture = await render('OWNER');
    buttonNamed(fixture, 'Invite').click();
    await settle(fixture);
    typeInto(fixture, '#invite-email', 'c@example.test');
    submit(fixture, '#invite-form');
    await settle(fixture);

    buttonNamed(fixture, 'Copy link').click();
    await settle(fixture);

    expect(writeText).toHaveBeenCalledWith('http://localhost:4200/invitations/accept#organization=org-1&token=t');
    expect(textOf(fixture)).toContain('Copied');
    Reflect.deleteProperty(navigator, 'clipboard');
  });

  it("shows the server's reason when the invitation is refused", async () => {
    issue.mockRejectedValue(httpError(409, 'That email already has a pending invitation.'));
    const fixture = await render('ADMIN');
    buttonNamed(fixture, 'Invite').click();
    await settle(fixture);

    typeInto(fixture, '#invite-email', 'dup@example.test');
    submit(fixture, '#invite-form');
    await settle(fixture);

    expect(query(fixture, '#invite-form [role=alert]').textContent).toContain('already has a pending invitation');
    expect(host(fixture).querySelector('#issued-url')).toBeNull();
  });

  it('revokes a pending invitation after confirming', async () => {
    list.mockResolvedValue([pending('i-1', 'new.agent@example.test', 'AGENT')]);
    const fixture = await render('ADMIN');

    buttonNamed(fixture, 'Revoke invitation for new.agent@example.test').click();
    await settle(fixture);
    expect(textOf(fixture)).toContain('Revoke this invitation?');
    expect(revoke).not.toHaveBeenCalled();

    list.mockResolvedValue([]);
    buttonNamed(fixture, 'Revoke').click();
    await settle(fixture);

    expect(revoke).toHaveBeenCalledWith('org-1', 'i-1');
    expect(textOf(fixture)).toContain('No pending invitations');
    expect(query(fixture, '.vd-success-note').textContent).toContain('Invitation for new.agent@example.test revoked');
  });

  it('moves focus to the confirming button, and back to Revoke on Cancel', async () => {
    list.mockResolvedValue([pending('i-1', 'new.agent@example.test', 'AGENT')]);
    const fixture = await render('ADMIN');
    const afterFocus = async () => {
      await settle(fixture);
      await new Promise((resolve) => setTimeout(resolve));
    };

    buttonNamed(fixture, 'Revoke invitation for new.agent@example.test').click();
    await afterFocus();
    expect(document.activeElement?.getAttribute('aria-label')).toBe(
      'Confirm revoking the invitation for new.agent@example.test',
    );

    buttonNamed(fixture, 'Cancel').click();
    await afterFocus();
    expect(document.activeElement?.getAttribute('aria-label')).toBe('Revoke invitation for new.agent@example.test');
    expect(revoke).not.toHaveBeenCalled();
  });

  it("doesn't offer to revoke admin invitations to admins, nor anything to roles that only read", async () => {
    list.mockResolvedValue([pending('i-1', 'boss@example.test', 'ADMIN'), pending('i-2', 'a@example.test', 'AGENT')]);
    const fixture = await render('ADMIN');

    const rows = host(fixture).querySelectorAll('tbody tr');
    expect(rows[0].textContent).not.toContain('Revoke');
    expect(rows[1].textContent).toContain('Revoke');
  });

  it('keeps one primary action: the Invite button gives way to the form, and comes back on Cancel', async () => {
    const fixture = await render('ADMIN');

    buttonNamed(fixture, 'Invite').click();
    await settle(fixture);
    expect(host(fixture).querySelector('#invite-open')).toBeNull();
    expect(host(fixture).querySelector('#invite-form')).not.toBeNull();

    buttonNamed(fixture, 'Cancel').click();
    await settle(fixture);
    expect(host(fixture).querySelector('#invite-form')).toBeNull();
    expect(host(fixture).querySelector('#invite-open')).not.toBeNull();
  });

  it('explains the role being chosen', async () => {
    const fixture = await render('OWNER');
    buttonNamed(fixture, 'Invite').click();
    await settle(fixture);
    expect(query(fixture, '#invite-role-hint').textContent).toContain('Works on requests');

    const select = query<HTMLSelectElement>(fixture, '#invite-role');
    select.value = 'CUSTOMER';
    select.dispatchEvent(new Event('change'));
    await settle(fixture);

    expect(query(fixture, '#invite-role-hint').textContent).toContain('follows only their own');
  });

  it('shows expiry as a relative time, with the exact date on hover', async () => {
    const inThreeDays = new Date(Date.now() + 3 * 86_400_000 + 60_000).toISOString();
    list.mockResolvedValue([{ ...pending('i-1', 'soon@example.test', 'AGENT'), expiresAt: inThreeDays }]);

    const fixture = await render('ADMIN');

    const expires = query(fixture, '.expires');
    expect(expires.textContent).toContain('in 3 days');
    expect(expires.getAttribute('title')).toBeTruthy();
    expect(query(fixture, '.vd-count').textContent?.trim()).toBe('1 pending');
  });
});
