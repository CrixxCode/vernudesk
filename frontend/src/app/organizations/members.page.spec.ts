import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { httpError, query, settle, textOf } from '../../testing/dom';
import { AuthService } from '../auth/auth.service';
import { ActiveOrganization } from '../shell/active-organization';
import { MembersPage } from './members.page';
import { AccountOrganization, OrganizationsService } from './organizations.service';

describe('MembersPage', () => {
  const organization: AccountOrganization = { id: 'org-1', slug: 'demo', name: 'Demo Support', role: 'AGENT' };
  let members: ReturnType<typeof vi.fn>;

  async function render() {
    TestBed.configureTestingModule({
      imports: [MembersPage],
      providers: [
        provideRouter([]),
        ActiveOrganization,
        { provide: OrganizationsService, useValue: { members } },
        {
          provide: AuthService,
          useValue: { account: signal({ id: 'u-2', email: 'agent@demo.vernudesk.test', displayName: 'Ana Agent' }) },
        },
      ],
    });
    TestBed.inject(ActiveOrganization).set(organization);
    const fixture = TestBed.createComponent(MembersPage);
    await settle(fixture);
    return fixture;
  }

  beforeEach(() => {
    members = vi.fn();
  });

  it('lists the members of the open organization and marks the account', async () => {
    members.mockResolvedValue([
      { userId: 'u-1', displayName: 'Olivia Owner', role: 'OWNER' },
      { userId: 'u-2', displayName: 'Ana Agent', role: 'AGENT' },
    ]);

    const fixture = await render();

    expect(members).toHaveBeenCalledWith('org-1');
    const rows = (fixture.nativeElement as HTMLElement).querySelectorAll('tbody tr');
    expect(rows.length).toBe(2);
    expect(rows[0].textContent).toContain('Olivia Owner');
    expect(rows[0].textContent).toContain('Owner');
    expect(rows[0].textContent).not.toContain('You');
    expect(rows[1].textContent).toContain('You');
    expect(rows[1].querySelector('.vd-avatar')?.textContent?.trim()).toBe('AA');
  });

  it("explains when the role can't see members (403 from the server)", async () => {
    members.mockRejectedValue(httpError(403));

    const fixture = await render();

    expect(textOf(fixture)).toContain('Members are visible to the team only');
    expect((fixture.nativeElement as HTMLElement).querySelector('table')).toBeNull();
    expect((fixture.nativeElement as HTMLElement).querySelector('[role=alert]')).toBeNull();
  });

  it('says the server is unreachable on other failures and tries again on request', async () => {
    members.mockRejectedValueOnce(httpError(0)).mockResolvedValue([
      { userId: 'u-2', displayName: 'Ana Agent', role: 'AGENT' },
    ]);

    const fixture = await render();
    expect(query(fixture, '[role=alert]').textContent).toContain("We couldn't reach VernuDesk");

    query<HTMLButtonElement>(fixture, '.retry button').click();
    await settle(fixture);

    expect(members).toHaveBeenCalledTimes(2);
    expect((fixture.nativeElement as HTMLElement).querySelectorAll('tbody tr').length).toBe(1);
  });

  it('orders members by role, then by name, and shows how many there are', async () => {
    members.mockResolvedValue([
      { userId: 'u-4', displayName: 'Zoe Customer', role: 'CUSTOMER' },
      { userId: 'u-3', displayName: 'Bea Agent', role: 'AGENT' },
      { userId: 'u-1', displayName: 'Olivia Owner', role: 'OWNER' },
      { userId: 'u-2', displayName: 'Ana Agent', role: 'AGENT' },
    ]);

    const fixture = await render();

    const names = [...(fixture.nativeElement as HTMLElement).querySelectorAll('tbody .vd-person strong')].map((cell) =>
      cell.textContent?.trim(),
    );
    expect(names).toEqual(['Olivia Owner', 'Ana Agent', 'Bea Agent', 'Zoe Customer']);
    expect(query(fixture, '.vd-count').textContent?.trim()).toBe('4 members');
    expect(query(fixture, 'tbody .vd-chip').getAttribute('data-role')).toBe('OWNER');
  });

  it('keeps the table shape while loading', async () => {
    members.mockReturnValue(new Promise(() => undefined));

    const fixture = await render();

    expect(query(fixture, '[aria-busy=true] [role=status]').textContent).toContain('Loading members');
    expect((fixture.nativeElement as HTMLElement).querySelectorAll('.vd-skeleton--circle').length).toBe(4);
  });
});
