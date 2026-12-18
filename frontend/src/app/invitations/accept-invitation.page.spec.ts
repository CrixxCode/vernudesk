import { Location } from '@angular/common';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, provideRouter } from '@angular/router';
import { BehaviorSubject } from 'rxjs';

import { httpError, query, settle, submit, textOf, typeInto } from '../../testing/dom';
import { Account, AuthService } from '../auth/auth.service';
import { AcceptInvitationPage } from './accept-invitation.page';
import { InvitationPreview, InvitationsService } from './invitations.service';

const ORGANIZATION = '01a25d08-b68e-7c42-b1c9-7b919407a02e';
const TOKEN = 'SnwJBgsLf_ujMuHfmJ8V8nuEVFqZYgRxTNc7qF2tVwI';
const OTHER_TOKEN = '7g8s5BPq6D6l1l0E5tlF-q-9A5IIhE_CzDAo6NjU5ts';
const LINK = { organizationId: ORGANIZATION, token: TOKEN };
const fragmentFor = (token: string) => `organization=${ORGANIZATION}&token=${token}`;

const invitation = (overrides: Partial<InvitationPreview> = {}): InvitationPreview => ({
  organizationName: 'Demo Organization',
  email: 'new.person@example.test',
  role: 'CUSTOMER',
  expiresAt: '2026-12-23T00:00:00Z',
  accountExists: false,
  ...overrides,
});

describe('AcceptInvitationPage', () => {
  let fragment: BehaviorSubject<string | null>;
  let account: ReturnType<typeof signal<Account | null>>;
  let invitations: { preview: ReturnType<typeof vi.fn>; accept: ReturnType<typeof vi.fn> };
  let auth: { account: typeof account; signIn: ReturnType<typeof vi.fn>; signOut: ReturnType<typeof vi.fn> };

  function setUp(initialFragment: string | null, signedInAs: string | null = null) {
    fragment = new BehaviorSubject(initialFragment);
    account = signal<Account | null>(signedInAs ? { id: 'a1', email: signedInAs, displayName: 'Someone' } : null);
    invitations = { preview: vi.fn(), accept: vi.fn() };
    auth = { account, signIn: vi.fn(), signOut: vi.fn().mockResolvedValue(undefined) };
    TestBed.configureTestingModule({
      imports: [AcceptInvitationPage],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { fragment } },
        { provide: InvitationsService, useValue: invitations },
        { provide: AuthService, useValue: auth },
      ],
    });
  }

  async function render() {
    const fixture = TestBed.createComponent(AcceptInvitationPage);
    await settle(fixture);
    return fixture;
  }

  it('rejects a link without a valid organization and token, without calling the server', async () => {
    setUp('organization=bad');

    const fixture = await render();

    expect(textOf(fixture)).toContain("This invitation can't be used");
    expect(invitations.preview).not.toHaveBeenCalled();
  });

  it('removes the token from the address bar', async () => {
    setUp(fragmentFor(TOKEN));
    invitations.preview.mockResolvedValue(invitation());
    const replaceState = vi.spyOn(TestBed.inject(Location), 'replaceState');

    await render();

    expect(replaceState).toHaveBeenCalled();
    expect(replaceState.mock.calls.every(([path]) => !String(path).includes(TOKEN))).toBe(true);
  });

  it('says the invitation is not usable when the server does not find it', async () => {
    setUp(fragmentFor(TOKEN));
    invitations.preview.mockRejectedValue(httpError(404));

    const fixture = await render();

    expect(textOf(fixture)).toContain("This invitation can't be used");
  });

  it('asks a new person for a name and a password', async () => {
    setUp(fragmentFor(TOKEN));
    invitations.preview.mockResolvedValue(invitation());

    const fixture = await render();

    expect(invitations.preview).toHaveBeenCalledWith(LINK);
    expect(textOf(fixture)).toContain('Join Demo Organization');
    expect(textOf(fixture)).toContain('Customer');
    query(fixture, '#invitation-name');
    query(fixture, '#invitation-new-password');
  });

  it('asks an existing account to sign in', async () => {
    setUp(fragmentFor(TOKEN));
    invitations.preview.mockResolvedValue(invitation({ accountExists: true }));

    const fixture = await render();

    expect(textOf(fixture)).toContain('An account already uses this email');
    query(fixture, '#invitation-password');
  });

  it('only asks to confirm when signed in with the invited account, whatever the case', async () => {
    setUp(fragmentFor(TOKEN), 'New.Person@Example.test');
    invitations.preview.mockResolvedValue(invitation({ accountExists: true }));

    const fixture = await render();

    expect(query(fixture, 'button.vd-button--primary').textContent).toContain('Join Demo Organization');
  });

  it('asks to sign out when signed in with another account', async () => {
    setUp(fragmentFor(TOKEN), 'someone.else@example.test');
    invitations.preview.mockResolvedValue(invitation({ accountExists: true }));

    const fixture = await render();

    expect(textOf(fixture)).toContain('This invitation is for another email address');
    expect(query(fixture, 'button.vd-button--primary').textContent).toContain('Sign out and continue');
  });

  it('keeps short passwords from reaching the server', async () => {
    setUp(fragmentFor(TOKEN));
    invitations.preview.mockResolvedValue(invitation());
    const fixture = await render();
    typeInto(fixture, '#invitation-name', 'New Person');
    typeInto(fixture, '#invitation-new-password', 'short');

    submit(fixture);
    await settle(fixture);

    expect(query(fixture, '#invitation-password-hint').className).toBe('vd-field-error');
    expect(invitations.accept).not.toHaveBeenCalled();
  });

  it('creates the account, signs in and opens the organization', async () => {
    setUp(fragmentFor(TOKEN));
    invitations.preview.mockResolvedValue(invitation());
    invitations.accept.mockResolvedValue({ organizationId: ORGANIZATION, userId: 'u1', role: 'CUSTOMER' });
    auth.signIn.mockResolvedValue({ id: 'u1', email: 'new.person@example.test', displayName: 'New Person' });
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const fixture = await render();
    typeInto(fixture, '#invitation-name', '  New Person ');
    typeInto(fixture, '#invitation-new-password', 'a-long-enough-password');

    submit(fixture);
    await settle(fixture);

    expect(invitations.accept).toHaveBeenCalledWith(LINK, { displayName: 'New Person', password: 'a-long-enough-password' });
    expect(auth.signIn).toHaveBeenCalledWith('new.person@example.test', 'a-long-enough-password');
    expect(navigate).toHaveBeenCalledWith(['/o', ORGANIZATION], { replaceUrl: true });
  });

  it('shows the reason the server gives for rejecting the details', async () => {
    setUp(fragmentFor(TOKEN));
    invitations.preview.mockResolvedValue(invitation());
    invitations.accept.mockRejectedValue(httpError(400, 'The password is too common.'));
    const fixture = await render();
    typeInto(fixture, '#invitation-name', 'New Person');
    typeInto(fixture, '#invitation-new-password', 'a-long-enough-password');

    submit(fixture);
    await settle(fixture);

    expect(query(fixture, '[role=alert]').textContent).toContain('The password is too common.');
  });

  it('loads a second link opened while the page is showing the first one', async () => {
    setUp('organization=bad');
    invitations.preview.mockResolvedValue(invitation({ organizationName: 'Second Organization' }));
    const fixture = await render();
    expect(textOf(fixture)).toContain("This invitation can't be used");

    fragment.next(fragmentFor(OTHER_TOKEN));
    await settle(fixture);

    expect(invitations.preview).toHaveBeenCalledWith({ organizationId: ORGANIZATION, token: OTHER_TOKEN });
    expect(textOf(fixture)).toContain('Join Second Organization');
  });

  it('shows the invitation as a card and the password rule turning met while typing', async () => {
    setUp(fragmentFor(TOKEN));
    invitations.preview.mockResolvedValue(invitation());
    const fixture = await render();

    expect(query(fixture, '.invitation .vd-chip').textContent).toContain('Customer');
    expect(query(fixture, '.invitation .email').textContent).toContain('new.person@example.test');
    expect(query(fixture, '.vd-requirement').classList).not.toContain('is-met');

    typeInto(fixture, '#invitation-new-password', 'long-enough-password');
    await settle(fixture);

    expect(query(fixture, '.vd-requirement').classList).toContain('is-met');
    expect(query(fixture, '#invitation-password-hint').className).toBe('vd-hint');
  });
});
