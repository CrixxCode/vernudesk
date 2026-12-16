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

  it('says the credentials are wrong on 401 and clears the password', async () => {
    const fixture = await render();
    signIn.mockRejectedValue(httpError(401));
    typeInto(fixture, '#login-email', 'agent@demo.vernudesk.test');
    typeInto(fixture, '#login-password', 'wrong-password');

    submit(fixture);
    await settle(fixture);

    expect(query(fixture, '[role=alert]').textContent).toContain('Incorrect email or password.');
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
});
