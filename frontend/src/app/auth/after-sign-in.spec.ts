import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';

import { AccountOrganization, OrganizationsService } from '../organizations/organizations.service';
import { AfterSignIn, safeReturnUrl } from './after-sign-in';

describe('safeReturnUrl', () => {
  it('accepts paths inside the app', () => {
    expect(safeReturnUrl('/organizations')).toBe('/organizations');
    expect(safeReturnUrl('/o/123?tab=members')).toBe('/o/123?tab=members');
  });

  it.each([null, undefined, '', 'organizations', 'https://evil.example', '//evil.example', '/\\evil.example'])(
    'rejects %s',
    (value) => {
      expect(safeReturnUrl(value)).toBeNull();
    },
  );
});

describe('AfterSignIn', () => {
  const organization = (id: string): AccountOrganization => ({ id, slug: id, name: id, role: 'AGENT' });
  let list: ReturnType<typeof vi.fn>;
  let router: { navigate: ReturnType<typeof vi.fn>; navigateByUrl: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    list = vi.fn();
    router = { navigate: vi.fn().mockResolvedValue(true), navigateByUrl: vi.fn().mockResolvedValue(true) };
    TestBed.configureTestingModule({
      providers: [
        { provide: Router, useValue: router },
        { provide: OrganizationsService, useValue: { list } },
      ],
    });
  });

  it('returns to the requested page', async () => {
    await TestBed.inject(AfterSignIn).navigate('/o/abc');

    expect(router.navigateByUrl).toHaveBeenCalledWith('/o/abc', { replaceUrl: true });
    expect(list).not.toHaveBeenCalled();
  });

  it('ignores a return URL outside the app', async () => {
    list.mockResolvedValue([organization('a'), organization('b')]);

    await TestBed.inject(AfterSignIn).navigate('//evil.example');

    expect(router.navigateByUrl).not.toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['/organizations'], { replaceUrl: true });
  });

  it('opens the only organization directly', async () => {
    list.mockResolvedValue([organization('only')]);

    await TestBed.inject(AfterSignIn).navigate(null);

    expect(router.navigate).toHaveBeenCalledWith(['/o', 'only'], { replaceUrl: true });
  });

  it('shows the picker when there are none, several, or the list fails', async () => {
    const outcomes = [
      () => list.mockResolvedValue([]),
      () => list.mockResolvedValue([organization('a'), organization('b')]),
      () => list.mockRejectedValue(new Error('down')),
    ];
    for (const outcome of outcomes) {
      router.navigate.mockClear();
      outcome();

      await TestBed.inject(AfterSignIn).navigate(undefined);

      expect(router.navigate).toHaveBeenCalledWith(['/organizations'], { replaceUrl: true });
    }
  });
});
