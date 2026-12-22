import { Location } from '@angular/common';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { httpError, query, settle, textOf } from '../../testing/dom';
import { AuthService } from '../auth/auth.service';
import { OrganizationPickerPage } from './organization-picker.page';
import { OrganizationsService } from './organizations.service';

describe('OrganizationPickerPage', () => {
  let list: ReturnType<typeof vi.fn>;

  async function render(state: unknown = null) {
    TestBed.configureTestingModule({
      imports: [OrganizationPickerPage],
      providers: [
        provideRouter([]),
        { provide: OrganizationsService, useValue: { list } },
        { provide: Location, useValue: { getState: () => state } },
        {
          provide: AuthService,
          useValue: {
            account: signal({ id: 'u-1', email: 'ana@example.test', displayName: 'Ana Agent' }),
            signOut: vi.fn(),
          },
        },
      ],
    });
    const fixture = TestBed.createComponent(OrganizationPickerPage);
    await settle(fixture);
    return fixture;
  }

  beforeEach(() => {
    list = vi.fn();
  });

  it('lists each organization with its initials and the role there', async () => {
    list.mockResolvedValue([
      { id: 'org-1', slug: 'demo', name: 'Demo Support', role: 'AGENT' },
      { id: 'org-2', slug: 'lumen', name: 'Lumen Clinic', role: 'CUSTOMER' },
    ]);

    const fixture = await render();

    const links = [...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLAnchorElement>('ul[aria-label="Your organizations"] a')];
    expect(links.map((link) => link.getAttribute('href'))).toEqual(['/o/org-1', '/o/org-2']);
    expect(links[0].querySelector('.vd-org-tile')?.textContent?.trim()).toBe('DS');
    expect(links[1].querySelector('.vd-chip')?.getAttribute('data-role')).toBe('CUSTOMER');
  });

  it('shows a notice from another screen as information, not as an error', async () => {
    list.mockResolvedValue([{ id: 'org-1', slug: 'demo', name: 'Demo Support', role: 'AGENT' }]);

    const fixture = await render({ notice: "That organization isn't available to your account." });

    expect(query(fixture, '.vd-notice[role=status]').textContent).toContain("isn't available");
    expect((fixture.nativeElement as HTMLElement).querySelector('.vd-alert')).toBeNull();
  });

  it('explains how to join when the account has no organizations', async () => {
    list.mockResolvedValue([]);

    const fixture = await render();

    expect(textOf(fixture)).toContain('No organizations yet');
    expect((fixture.nativeElement as HTMLElement).querySelectorAll('.steps li').length).toBe(2);
  });

  it('says the server is unreachable when the list fails', async () => {
    list.mockRejectedValue(httpError(0));

    const fixture = await render();

    expect(query(fixture, '[role=alert]').textContent).toContain("We couldn't reach VernuDesk");
  });

  it('shows who is signed in, with a way out', async () => {
    list.mockResolvedValue([]);

    const fixture = await render();

    expect(query(fixture, 'vd-account-bar').textContent).toContain('Ana Agent');
    expect(query(fixture, 'vd-account-bar').textContent).toContain('ana@example.test');
    expect(query(fixture, 'vd-account-bar button').textContent).toContain('Sign out');
  });
});
