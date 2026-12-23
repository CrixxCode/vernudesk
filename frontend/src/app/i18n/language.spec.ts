import { HttpErrorResponse } from '@angular/common/http';
import { clearTranslations } from '@angular/localize';

import { indexingFailureText } from '../knowledge/knowledge-rules';
import { detailOf } from '../shared/problem';
import { relativeTime } from '../shared/relative-time';
import { fileSize } from '../tickets/ticket-rules';
import { LANGUAGE_STORAGE_KEY, SPANISH_TRANSLATIONS_URL, activeLanguage, activeLocale, preferredLanguage, startLanguage } from './language';

/** The id that `ng extract-i18n` gives to "Sign out" (src/locale/messages.json). */
const SIGN_OUT_ID = '2949848596707725099';

interface FakeView {
  view: Window;
  fetch: ReturnType<typeof vi.fn>;
  root: { lang: string };
}

function fakeView(options: { stored?: string | null; languages?: string[]; storageFails?: boolean; fetch?: ReturnType<typeof vi.fn> }): FakeView {
  const root = { lang: '' };
  const fetch = options.fetch ?? vi.fn();
  const view = {
    localStorage: {
      getItem: (key: string) => {
        if (options.storageFails) {
          throw new Error('blocked');
        }
        return key === LANGUAGE_STORAGE_KEY ? (options.stored ?? null) : null;
      },
    },
    navigator: { languages: options.languages ?? ['en-US'], language: options.languages?.[0] ?? 'en-US' },
    document: { documentElement: root },
    fetch,
  } as unknown as Window;
  return { view, fetch, root };
}

function translationsResponse(translations: Record<string, string>) {
  return vi.fn().mockResolvedValue({ ok: true, json: () => Promise.resolve({ locale: 'es-CO', translations }) });
}

describe('preferredLanguage', () => {
  it('keeps a stored choice', () => {
    expect(preferredLanguage('es', ['en-US'])).toBe('es');
    expect(preferredLanguage('en', ['es-CO'])).toBe('en');
  });

  it('follows the first supported language of the browser, any Spanish included', () => {
    expect(preferredLanguage(null, ['es-CO', 'en'])).toBe('es');
    expect(preferredLanguage(null, ['fr-FR', 'ES-mx'])).toBe('es');
    expect(preferredLanguage(null, ['de', 'en-GB', 'es'])).toBe('en');
  });

  it('ignores unknown stored values and falls back to English', () => {
    expect(preferredLanguage('fr', ['fr-FR'])).toBe('en');
    expect(preferredLanguage(undefined, [])).toBe('en');
  });
});

describe('startLanguage', () => {
  afterEach(async () => {
    clearTranslations();
    await startLanguage(fakeView({ stored: 'en' }).view);
  });

  it('starts in English without loading any file', async () => {
    const { view, fetch, root } = fakeView({ languages: ['en-US'] });

    expect(await startLanguage(view)).toBe('en');
    expect(fetch).not.toHaveBeenCalled();
    expect(root.lang).toBe('en');
    expect(activeLocale()).toBe('en-US');
    expect($localize`Sign out`).toBe('Sign out');
  });

  it('loads the Spanish translations before the application uses them', async () => {
    const { view, fetch, root } = fakeView({ stored: 'es', fetch: translationsResponse({ [SIGN_OUT_ID]: 'Cerrar sesión' }) });

    expect(await startLanguage(view)).toBe('es');
    expect(fetch).toHaveBeenCalledWith(SPANISH_TRANSLATIONS_URL, { cache: 'no-cache' });
    expect(root.lang).toBe('es');
    expect(activeLanguage()).toBe('es');
    expect(activeLocale()).toBe('es-CO');
    expect($localize`Sign out`).toBe('Cerrar sesión');
  });

  it('starts in English when the Spanish file cannot be loaded', async () => {
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => undefined);
    const { view, root } = fakeView({ stored: 'es', fetch: vi.fn().mockResolvedValue({ ok: false, status: 404 }) });

    expect(await startLanguage(view)).toBe('en');
    expect(root.lang).toBe('en');
    expect(warn).toHaveBeenCalled();
    warn.mockRestore();
  });

  it('uses the browser language when the storage is blocked', async () => {
    const { view } = fakeView({ storageFails: true, languages: ['es-CO'], fetch: translationsResponse({}) });

    expect(await startLanguage(view)).toBe('es');
  });
});

describe('in Spanish', () => {
  const now = Date.parse('2026-12-18T10:00:00Z');

  beforeEach(async () => {
    await startLanguage(fakeView({ stored: 'es', fetch: translationsResponse({}) }).view);
  });

  afterEach(async () => {
    clearTranslations();
    await startLanguage(fakeView({ stored: 'en' }).view);
  });

  it('formats sizes and relative times for Colombia', () => {
    expect(fileSize(2_516_582)).toBe('2,4\u00a0MB');
    expect(fileSize(2048)).toBe('2\u00a0KB');
    expect(relativeTime('2026-12-25T10:00:00Z', now)).toBe('dentro de 7 días');
    expect(relativeTime('2026-12-18T09:45:00Z', now)).toBe('hace 15 minutos');
  });

  it('never shows the English detail of a backend problem', () => {
    const error = new HttpErrorResponse({ status: 400, error: { status: 400, detail: 'Enter a title.' } });

    expect(detailOf(error)).toBeUndefined();
  });

  it('shows a known indexing failure with its number in Colombian format, and an unknown one as a general message', () => {
    expect(indexingFailureText('The PDF has more than 2000000 characters of text.')).toBe('The PDF has more than 2.000.000 characters of text.');
    expect(indexingFailureText('Something the frontend does not know.')).toBe('The document could not be indexed.');
  });
});

describe('in English', () => {
  it('shows the backend detail and unknown indexing failures as they came', () => {
    const error = new HttpErrorResponse({ status: 400, error: { status: 400, detail: 'Enter a title.' } });

    expect(detailOf(error)).toBe('Enter a title.');
    expect(indexingFailureText('Something new.')).toBe('Something new.');
    expect(indexingFailureText('Indexing failed after 5 attempts.')).toBe('Indexing failed after 5 attempts.');
    expect(indexingFailureText(null)).toBe('The document could not be indexed.');
  });
});
