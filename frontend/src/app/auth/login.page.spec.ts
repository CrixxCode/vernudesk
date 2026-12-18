import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap } from '@angular/router';

import { httpError, query, settle, submit, textOf, typeInto } from '../../testing/dom';
import { AfterSignIn } from './after-sign-in';
import { AuthService } from './auth.service';
import { LoginPage } from './login.page';

describe('LoginPage', () => {
  let signIn: ReturnType<typeof vi.fn>;
  let navigate: ReturnType<typeof vi.fn>;

  async function render(returnUrl?: string) {
    signIn = vi.fn();
    navigate = vi.fn().mockResolvedValue(undefined);
    TestBed.configureTestingModule({
      imports: [LoginPage],
      providers: [
        { provide: AuthService, useValue: { signIn } },
        { provide: AfterSignIn, useValue: { navigate } },
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { queryParamMap: convertToParamMap(returnUrl ? { returnUrl } : {}) } },
        },
      ],
    });
    const fixture = TestBed.createComponent(LoginPage);
    await settle(fixture);
    return fixture;
  }

  it('asks for the missing fields without calling the server', async () => {
    const fixture = await render();

    submit(fixture);
    await settle(fixture);

    expect(textOf(fixture)).toContain('Enter the email address of your account.');
    expect(textOf(fixture)).toContain('Enter your password.');
    expect(query(fixture, '#login-email').getAttribute('aria-describedby')).toBe('login-email-error');
    expect(signIn).not.toHaveBeenCalled();
  });

  it('moves focus to the first field that needs fixing', async () => {
    const fixture = await render();

    submit(fixture);
    await settle(fixture);
    expect(document.activeElement?.id).toBe('login-email');

    typeInto(fixture, '#login-email', 'owner@example.test');
    submit(fixture);
    await settle(fixture);
    expect(document.activeElement?.id).toBe('login-password');
  });

  it('says the credentials are wrong on 401 and clears the password', async () => {
    const fixture = await render();
    signIn.mockRejectedValue(httpError(401));
    typeInto(fixture, '#login-email', 'agent@demo.vernudesk.test');
    typeInto(fixture, '#login-password', 'wrong-password');

    submit(fixture);
    await settle(fixture);

    expect(query(fixture, '[role=alert]').textContent).toContain('Incorrect email or password. Check both and try again.');
    expect(query<HTMLInputElement>(fixture, '#login-password').value).toBe('');
    expect(navigate).not.toHaveBeenCalled();
  });

  it('says the server is unreachable on other failures', async () => {
    const fixture = await render();
    signIn.mockRejectedValue(httpError(0));
    typeInto(fixture, '#login-email', 'agent@demo.vernudesk.test');
    typeInto(fixture, '#login-password', 'whatever-password');

    submit(fixture);
    await settle(fixture);

    expect(query(fixture, '[role=alert]').textContent).toContain("We couldn't reach VernuDesk");
  });

  it('signs in with the trimmed email and continues to the requested page', async () => {
    const fixture = await render('/o/abc');
    signIn.mockResolvedValue({ id: 'a1', email: 'agent@demo.vernudesk.test', displayName: 'Agent' });
    typeInto(fixture, '#login-email', '  agent@demo.vernudesk.test ');
    typeInto(fixture, '#login-password', 'VernuDesk-Demo-2026');

    submit(fixture);
    await settle(fixture);

    expect(signIn).toHaveBeenCalledWith('agent@demo.vernudesk.test', 'VernuDesk-Demo-2026');
    expect(navigate).toHaveBeenCalledWith('/o/abc');
  });

  it('explains that password reset is not available yet', async () => {
    const fixture = await render();
    const link = query<HTMLButtonElement>(fixture, '.vd-link');
    expect(query(fixture, '#login-reset-note').hidden).toBe(true);

    link.click();
    await settle(fixture);

    expect(link.getAttribute('aria-expanded')).toBe('true');
    expect(query(fixture, '#login-reset-note').hidden).toBe(false);
    expect(signIn).not.toHaveBeenCalled();
  });

  it('shows and hides the password', async () => {
    const fixture = await render();
    const toggle = query<HTMLButtonElement>(fixture, '.vd-field__action');

    toggle.click();
    await settle(fixture);

    expect(query<HTMLInputElement>(fixture, '#login-password').type).toBe('text');
    expect(toggle.getAttribute('aria-label')).toBe('Hide password');
  });

  it('warns while Caps Lock is on in the password field', async () => {
    const fixture = await render();
    const password = query<HTMLInputElement>(fixture, '#login-password');
    const capsLockKey = (on: boolean) => {
      const event = new KeyboardEvent('keyup', { key: 'a' });
      Object.defineProperty(event, 'getModifierState', { value: (key: string) => key === 'CapsLock' && on });
      password.dispatchEvent(event);
    };

    capsLockKey(true);
    await settle(fixture);
    expect(query(fixture, '#login-caps-lock').textContent).toContain('Caps Lock is on');
    expect(password.getAttribute('aria-describedby')).toBe('login-caps-lock');

    capsLockKey(false);
    await settle(fixture);
    expect((fixture.nativeElement as HTMLElement).querySelector('#login-caps-lock')).toBeNull();
    expect(password.hasAttribute('aria-describedby')).toBe(false);
  });

  it('explains how to get an account', async () => {
    const fixture = await render();

    expect(textOf(fixture)).toContain('People join VernuDesk through an invitation');
  });
});
