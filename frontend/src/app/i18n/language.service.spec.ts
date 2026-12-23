import { TestBed } from '@angular/core/testing';

import { query } from '../../testing/dom';
import { LANGUAGE_STORAGE_KEY } from './language';
import { LanguageService } from './language.service';
import { LanguageSwitch } from './language-switch';

describe('LanguageService', () => {
  let reload: ReturnType<typeof vi.spyOn>;

  beforeEach(() => {
    localStorage.clear();
    reload = vi.spyOn(LanguageService.prototype as unknown as { reload(): void }, 'reload').mockImplementation(() => undefined);
  });

  afterEach(() => {
    reload.mockRestore();
    localStorage.clear();
  });

  it('stores a new language and reloads the page', () => {
    const service = TestBed.inject(LanguageService);

    service.change('es');

    expect(localStorage.getItem(LANGUAGE_STORAGE_KEY)).toBe('es');
    expect(reload).toHaveBeenCalledOnce();
  });

  it('does nothing when the language is the current one', () => {
    const service = TestBed.inject(LanguageService);

    service.change(service.current);

    expect(localStorage.getItem(LANGUAGE_STORAGE_KEY)).toBeNull();
    expect(reload).not.toHaveBeenCalled();
  });

  it('offers each language by its own name', () => {
    expect(TestBed.inject(LanguageService).options.map((option) => option.label)).toEqual(['English', 'Español']);
  });

  describe('LanguageSwitch', () => {
    it('marks the current language and changes to the one chosen', async () => {
      const fixture = TestBed.createComponent(LanguageSwitch);
      await fixture.whenStable();

      expect(query(fixture, '#vd-language-switch-en').getAttribute('aria-pressed')).toBe('true');
      expect(query(fixture, '#vd-language-switch-es').getAttribute('aria-pressed')).toBe('false');
      expect(query(fixture, '#vd-language-switch-es').getAttribute('lang')).toBe('es');

      query<HTMLButtonElement>(fixture, '#vd-language-switch-es').click();

      expect(localStorage.getItem(LANGUAGE_STORAGE_KEY)).toBe('es');
      expect(reload).toHaveBeenCalledOnce();
    });
  });
});
