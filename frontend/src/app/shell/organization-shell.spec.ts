import { Location } from '@angular/common';
import { Component, Injectable, inject, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';

import { httpError, query, settle, textOf } from '../../testing/dom';
import { AssistantService } from '../assistant/assistant.service';
import { AuthService } from '../auth/auth.service';
import { LANGUAGE_STORAGE_KEY } from '../i18n/language';
import { LanguageService } from '../i18n/language.service';
import { AccountOrganization, OrganizationsService } from '../organizations/organizations.service';
import { ActiveOrganization } from './active-organization';
import { OrganizationShell } from './organization-shell';
import { ShellCrumb } from './shell-crumb';

/** Stands in for the pages outside the shell (picker, sign-in). */
@Component({ selector: 'vd-test-page', template: '<p>Outside</p>' })
class OutsidePage {}

/** Stands in for a page inside the shell: it reads the organization the shell provides. */
@Component({ selector: 'vd-test-child', template: '<p class="child">Page of {{ active.organization()?.name }}</p>' })
class ChildPage {
  protected readonly active = inject(ActiveOrganization);

  constructor() {
    inject(ShellCrumbProbe).crumb.set(inject(ShellCrumb));
  }
}

/** Hands the test the ShellCrumb the shell provides to its pages. */
@Injectable({ providedIn: 'root' })
class ShellCrumbProbe {
  readonly crumb = signal<ShellCrumb | null>(null);
}

describe('OrganizationShell', () => {
  const demo: AccountOrganization = { id: 'org-1', slug: 'demo', name: 'Demo Support', role: 'OWNER' };
  const lumen: AccountOrganization = { id: 'org-2', slug: 'lumen', name: 'Lumen Clinic', role: 'CUSTOMER' };
  let get: ReturnType<typeof vi.fn>;
  let list: ReturnType<typeof vi.fn>;
  let signOut: ReturnType<typeof vi.fn>;

  async function open(url: string) {
    TestBed.configureTestingModule({
      providers: [
        provideRouter(
          [
            {
              path: 'o/:organizationId',
              component: OrganizationShell,
              children: [
                { path: '', component: ChildPage },
                { path: 'members', component: ChildPage },
                { path: 'invitations', component: ChildPage },
                { path: 'tickets', component: ChildPage },
                { path: 'tickets/:ticketId', component: ChildPage },
                { path: 'knowledge', component: ChildPage },
                { path: 'knowledge/:documentId', component: ChildPage },
              ],
            },
            { path: 'organizations', component: OutsidePage },
            { path: 'login', component: OutsidePage },
          ],
          withComponentInputBinding(),
        ),
        { provide: OrganizationsService, useValue: { get, list } },
        { provide: AssistantService, useValue: { ask: vi.fn() } },
        {
          provide: AuthService,
          useValue: {
            account: signal({ id: 'u-1', email: 'owner@demo.vernudesk.test', displayName: 'Olivia Owner' }),
            signOut,
          },
        },
      ],
    });
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(url);
    await settle(harness.fixture);
    return harness;
  }

  const host = (harness: RouterTestingHarness) => harness.fixture.nativeElement as HTMLElement;
  const navLabels = (harness: RouterTestingHarness) =>
    [...host(harness).querySelectorAll('.vd-nav-item')].map((item) => item.textContent?.trim());

  beforeEach(() => {
    localStorage.clear();
    get = vi.fn((id: string) => Promise.resolve(id === 'org-2' ? lumen : demo));
    list = vi.fn().mockResolvedValue([demo, lumen]);
    signOut = vi.fn().mockResolvedValue(undefined);
  });

  afterEach(() => {
    localStorage.clear();
    document.documentElement.removeAttribute('data-theme');
  });

  it('opens the organization the server confirms and shares it with the page', async () => {
    const harness = await open('/o/org-1');

    expect(get).toHaveBeenCalledWith('org-1');
    expect(query(harness.fixture, '.child').textContent).toContain('Demo Support');
    expect(query(harness.fixture, '#vd-organization-button').getAttribute('aria-label')).toBe(
      'Demo Support, Owner. Switch organization',
    );
  });

  it('shows Home, the Inbox, Knowledge, Members and Invitations to an owner and marks the open section', async () => {
    const harness = await open('/o/org-1/members');

    expect(navLabels(harness)).toEqual(['Home', 'Inbox', 'Knowledge', 'Members', 'Invitations']);
    expect(query(harness.fixture, '.vd-nav-item[aria-current=page]').textContent).toContain('Members');
    expect(query(harness.fixture, '#vd-crumb-detail').textContent).toBe('Members');
  });

  it('shows Home, My requests and Help articles to a customer', async () => {
    const harness = await open('/o/org-2');

    expect(navLabels(harness)).toEqual(['Home', 'My requests', 'Help articles']);
  });

  it('names the section from the address even when the sidebar does not offer it', async () => {
    const harness = await open('/o/org-2/members');

    expect(navLabels(harness)).toEqual(['Home', 'My requests', 'Help articles']);
    expect(query(harness.fixture, '#vd-crumb-detail').textContent).toBe('Members');
  });

  it('offers New ticket to the staff and New request to a customer', async () => {
    const owner = await open('/o/org-1');
    expect(query(owner.fixture, '#vd-new-ticket').getAttribute('aria-label')).toBe('New ticket');
    expect(query(owner.fixture, '#vd-new-ticket').getAttribute('href')).toBe('/o/org-1/tickets/new');

    TestBed.resetTestingModule();
    const customer = await open('/o/org-2');
    expect(query(customer.fixture, '#vd-new-ticket').getAttribute('aria-label')).toBe('New request');
  });

  it('offers Upload PDF and New article in the library to those who manage it, and New request to a customer there', async () => {
    const owner = await open('/o/org-1/knowledge');
    expect(query(owner.fixture, '#vd-crumb-detail').textContent).toBe('Knowledge');
    expect(query(owner.fixture, '#vd-new-article').getAttribute('href')).toBe('/o/org-1/knowledge/new');
    expect(query(owner.fixture, '#vd-upload-pdf').getAttribute('href')).toBe('/o/org-1/knowledge/upload');
    expect(host(owner).querySelector('#vd-new-ticket')).toBeNull();

    TestBed.inject(ShellCrumbProbe).crumb()!.set('Refund policy');
    await settle(owner.fixture);
    expect(query(owner.fixture, '#vd-crumb-section').getAttribute('href')).toBe('/o/org-1/knowledge');
    expect(query(owner.fixture, '#vd-crumb-section').textContent).toBe('Knowledge');

    TestBed.resetTestingModule();
    const customer = await open('/o/org-2/knowledge');
    expect(query(customer.fixture, '#vd-crumb-detail').textContent).toBe('Help articles');
    expect(host(customer).querySelector('#vd-new-article')).toBeNull();
    expect(query(customer.fixture, '#vd-new-ticket').getAttribute('aria-label')).toBe('New request');
  });

  it('keeps the ticket section marked inside a ticket and shows the page set by it in the path', async () => {
    const harness = await open('/o/org-1/tickets/t-1');

    expect(query(harness.fixture, '.vd-nav-item[aria-current=page]').textContent).toContain('Inbox');
    expect(query(harness.fixture, '#vd-crumb-detail').textContent).toBe('Inbox');

    TestBed.inject(ShellCrumbProbe).crumb()!.set('Printer offline');
    await settle(harness.fixture);

    expect(query(harness.fixture, '#vd-crumb-section').getAttribute('href')).toBe('/o/org-1/tickets');
    expect(query(harness.fixture, '#vd-crumb-detail').textContent).toBe('Printer offline');
  });

  it('goes back to the picker with a notice when the organization is not available (404)', async () => {
    get.mockRejectedValue(httpError(404));

    const harness = await open('/o/someone-elses');

    expect(TestBed.inject(Location).path()).toBe('/organizations');
    expect(TestBed.inject(Location).getState()).toEqual(
      expect.objectContaining({ notice: "That organization isn't available to your account." }),
    );
    expect(host(harness).querySelector('#vd-shell')).toBeNull();
  });

  it('says the server is unreachable on other failures', async () => {
    get.mockRejectedValue(httpError(0));

    const harness = await open('/o/org-1');

    expect(textOf(harness.fixture)).toContain("We couldn't reach VernuDesk");
  });

  it('collapses the sidebar to icons and remembers it', async () => {
    const harness = await open('/o/org-1');
    const toggle = query<HTMLButtonElement>(harness.fixture, '#vd-collapse-toggle');
    expect(toggle.getAttribute('aria-expanded')).toBe('true');

    toggle.click();
    await settle(harness.fixture);

    expect(query(harness.fixture, '#vd-shell').hasAttribute('data-collapsed')).toBe(true);
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    expect(toggle.getAttribute('aria-label')).toBe('Expand sidebar');
    expect(localStorage.getItem('vd-sidebar-collapsed')).toBe('1');
    expect(query(harness.fixture, '#vd-crumbs').textContent).toContain('Demo Support');
  });

  it('toggles the sidebar with [ and the assistant with J, and closes the assistant with Escape', async () => {
    const harness = await open('/o/org-1');
    const press = async (key: string) => {
      document.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true }));
      await settle(harness.fixture);
    };

    await press('[');
    expect(query(harness.fixture, '#vd-shell').hasAttribute('data-collapsed')).toBe(true);

    await press('j');
    expect(query(harness.fixture, '#vd-shell').hasAttribute('data-assistant-open')).toBe(true);
    expect(query(harness.fixture, '#vd-assistant').hasAttribute('inert')).toBe(false);
    // Opening puts the focus in the question box, ready to type.
    expect(document.activeElement?.id).toBe('vd-assistant-question');

    await press('Escape');
    expect(query(harness.fixture, '#vd-shell').hasAttribute('data-assistant-open')).toBe(false);
    expect(query(harness.fixture, '#vd-assistant').hasAttribute('inert')).toBe(true);
  });

  it('lists the organizations of the account in the selector, with the open one marked', async () => {
    const harness = await open('/o/org-1');

    query<HTMLButtonElement>(harness.fixture, '#vd-organization-button').click();
    await settle(harness.fixture);

    const menu = query(harness.fixture, '#vd-organization-menu');
    expect(menu.getAttribute('data-visible')).toBe('true');
    const items = [...menu.querySelectorAll('a.vd-menu__item')];
    expect(items.map((item) => item.getAttribute('href'))).toEqual(['/o/org-1', '/o/org-2']);
    expect(items[0].getAttribute('aria-current')).toBe('true');

    menu.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    await settle(harness.fixture);
    expect(menu.getAttribute('data-visible')).toBe('false');
  });

  it('changes the theme from the account menu', async () => {
    const harness = await open('/o/org-1');
    query<HTMLButtonElement>(harness.fixture, '#vd-account-button').click();
    await settle(harness.fixture);

    const dark = [...host(harness).querySelectorAll<HTMLElement>('#vd-account-menu [role=menuitemradio]')].find((item) =>
      item.textContent?.includes('Dark'),
    )!;
    dark.click();
    await settle(harness.fixture);

    expect(document.documentElement.getAttribute('data-theme')).toBe('dark');
    expect(dark.getAttribute('aria-checked')).toBe('true');
    expect(query(harness.fixture, '#vd-account-menu').getAttribute('data-visible')).toBe('false');
  });

  it('changes the language from the account menu, which stores it and reloads the page', async () => {
    const reload = vi
      .spyOn(LanguageService.prototype as unknown as { reload(): void }, 'reload')
      .mockImplementation(() => undefined);
    const harness = await open('/o/org-1');
    query<HTMLButtonElement>(harness.fixture, '#vd-account-button').click();
    await settle(harness.fixture);

    expect(query(harness.fixture, '#vd-account-menu [role=menuitemradio][lang=en]').getAttribute('aria-checked')).toBe('true');
    query(harness.fixture, '#vd-account-menu [role=menuitemradio][lang=es]').click();
    await settle(harness.fixture);

    expect(localStorage.getItem(LANGUAGE_STORAGE_KEY)).toBe('es');
    expect(reload).toHaveBeenCalledOnce();
    expect(query(harness.fixture, '#vd-account-menu').getAttribute('data-visible')).toBe('false');
    reload.mockRestore();
  });

  it('opens the account menu from the keyboard, moves with the arrows and gives focus back on Escape', async () => {
    const harness = await open('/o/org-1');
    const trigger = query<HTMLButtonElement>(harness.fixture, '#vd-account-button');
    const menu = query(harness.fixture, '#vd-account-menu');
    const press = async (target: Element, key: string) => {
      target.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }));
      await settle(harness.fixture);
    };
    trigger.focus();

    await press(trigger, 'Enter');
    expect(menu.getAttribute('data-visible')).toBe('true');
    expect(trigger.getAttribute('aria-expanded')).toBe('true');
    expect(document.activeElement?.textContent).toContain('System');

    await press(document.activeElement!, 'ArrowDown');
    expect(document.activeElement?.textContent).toContain('Light');

    await press(document.activeElement!, 'Escape');
    expect(menu.getAttribute('data-visible')).toBe('false');
    expect(document.activeElement).toBe(trigger);
  });

  it('signs out and goes to the sign-in screen', async () => {
    const harness = await open('/o/org-1');

    query(harness.fixture, '#vd-account-button').click();
    await settle(harness.fixture);
    query(harness.fixture, '#vd-sign-out').click();
    await settle(harness.fixture);

    expect(signOut).toHaveBeenCalled();
    expect(TestBed.inject(Location).path()).toBe('/login');
  });
});
