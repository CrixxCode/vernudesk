import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { httpError, query, settle, textOf } from '../../testing/dom';
import { AuthService } from '../auth/auth.service';
import { OrganizationInvitationsService } from '../invitations/organization-invitations.service';
import { ActiveOrganization } from '../shell/active-organization';
import { OrganizationHomePage, greetingFor } from './organization-home.page';
import { OrganizationRole, OrganizationsService } from './organizations.service';

describe('OrganizationHomePage', () => {
  let members: ReturnType<typeof vi.fn>;
  let list: ReturnType<typeof vi.fn>;

  async function render(role: OrganizationRole) {
    TestBed.configureTestingModule({
      imports: [OrganizationHomePage],
      providers: [
        provideRouter([]),
        ActiveOrganization,
        { provide: OrganizationsService, useValue: { members } },
        { provide: OrganizationInvitationsService, useValue: { list } },
        {
          provide: AuthService,
          useValue: { account: signal({ id: 'u-1', email: 'owner@demo.vernudesk.test', displayName: 'Olivia Owner' }) },
        },
      ],
    });
    TestBed.inject(ActiveOrganization).set({ id: 'org-1', slug: 'demo', name: 'Demo Support', role });
    const fixture = TestBed.createComponent(OrganizationHomePage);
    await settle(fixture);
    return fixture;
  }

  const cards = (fixture: { nativeElement: unknown }) =>
    [...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLAnchorElement>('a.vd-nav-card')];

  beforeEach(() => {
    members = vi.fn().mockResolvedValue([{}, {}, {}, {}]);
    list = vi.fn().mockResolvedValue([{ status: 'PENDING' }, { status: 'EXPIRED' }, { status: 'PENDING' }]);
  });

  it('greets the account by first name with its role in the organization', async () => {
    const fixture = await render('OWNER');

    expect(query(fixture, 'h1').textContent).toContain('Olivia');
    expect(query(fixture, '.hero__eyebrow').textContent).toContain('Demo Support');
    expect(query(fixture, '.hero .vd-chip').textContent).toContain('Owner');
  });

  it('shows a figure for each section the role can open', async () => {
    const fixture = await render('OWNER');

    const [membersCard, invitationsCard] = cards(fixture);
    expect(membersCard.getAttribute('href')).toBe('/members');
    expect(membersCard.textContent).toContain('4 people with access');
    expect(invitationsCard.textContent).toContain('2 pending');
    expect(invitationsCard.textContent).toContain('admins, agents');
    expect(members).toHaveBeenCalledWith('org-1');
    expect(list).toHaveBeenCalledWith('org-1');
  });

  it('asks agents only for what they can read', async () => {
    const fixture = await render('AGENT');

    expect(cards(fixture).length).toBe(1);
    expect(list).not.toHaveBeenCalled();
  });

  it('keeps the card without a figure when it is not available', async () => {
    members.mockRejectedValue(httpError(0));

    const fixture = await render('ADMIN');

    const [membersCard] = cards(fixture);
    expect(membersCard.querySelector('.vd-skeleton')).toBeNull();
    expect(membersCard.textContent).not.toContain('with access');
  });

  it('shows customers what is coming for them, without sections or requests to the server', async () => {
    const fixture = await render('CUSTOMER');

    expect(cards(fixture).length).toBe(0);
    expect(textOf(fixture)).toContain('Your requests');
    expect(textOf(fixture)).toContain('Help center');
    expect(members).not.toHaveBeenCalled();
    expect(list).not.toHaveBeenCalled();
  });
});

describe('greetingFor', () => {
  it('follows the time of day', () => {
    expect(greetingFor(8)).toBe('Good morning');
    expect(greetingFor(14)).toBe('Good afternoon');
    expect(greetingFor(21)).toBe('Good evening');
    expect(greetingFor(2)).toBe('Good evening');
  });
});
