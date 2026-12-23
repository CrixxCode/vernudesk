import { loadTranslations } from '@angular/localize';

/**
 * Interface languages (VD-049, ADR-0012). English is the source language, the one written in the
 * code; Spanish comes from `src/locale/messages.es.json`. `$localize` translates each message once,
 * so the language is chosen before the application is imported and changing it reloads the page.
 *
 * This file must not import anything that uses `$localize` at module level: it runs before the
 * translations are loaded.
 */
export type Language = 'en' | 'es';

export const LANGUAGES: readonly Language[] = ['en', 'es'];

/** A display preference kept in this browser, like the theme (not session data, ADR-0005). */
export const LANGUAGE_STORAGE_KEY = 'vd-language';

/** Spanish uses Colombian formats for dates and numbers (ADR-0012). */
const LOCALES: Record<Language, string> = { en: 'en-US', es: 'es-CO' };

/** Relative to `<base href>`, so it works wherever the app is served. */
export const SPANISH_TRANSLATIONS_URL = 'i18n/messages.es.json';

let active: Language = 'en';

/** The language the page was started in. */
export function activeLanguage(): Language {
  return active;
}

/** The locale for dates and numbers (`LOCALE_ID`). */
export function activeLocale(): string {
  return LOCALES[active];
}

/**
 * The stored choice, or else the first supported language the browser asks for (any `es-*` is
 * Spanish), or else English.
 */
export function preferredLanguage(stored: string | null | undefined, browserLanguages: readonly string[]): Language {
  if (isLanguage(stored)) {
    return stored;
  }
  for (const tag of browserLanguages) {
    const primary = tag.toLowerCase().split('-')[0];
    if (isLanguage(primary)) {
      return primary;
    }
  }
  return 'en';
}

export function isLanguage(value: unknown): value is Language {
  return value === 'en' || value === 'es';
}

/** Translation files map message ids to text (the "simple JSON" of `ng extract-i18n`). */
interface TranslationFile {
  locale?: string;
  translations?: Record<string, string>;
}

/**
 * Chooses the language, loads its translations and marks the document. If the Spanish file can't
 * be loaded, the page starts in English rather than not at all.
 */
export async function startLanguage(view: Window = window): Promise<Language> {
  const language = preferredLanguage(readStored(view), view.navigator.languages ?? [view.navigator.language]);
  if (language === 'es') {
    try {
      const response = await view.fetch(SPANISH_TRANSLATIONS_URL, { cache: 'no-cache' });
      if (!response.ok) {
        throw new Error(`HTTP ${response.status}`);
      }
      const file = (await response.json()) as TranslationFile;
      loadTranslations(file.translations ?? {});
    } catch (error) {
      console.warn('Spanish translations could not be loaded; starting in English.', error);
      return use('en', view);
    }
  }
  return use(language, view);
}

function use(language: Language, view: Window): Language {
  active = language;
  $localize.locale = LOCALES[language];
  view.document.documentElement.lang = language;
  return language;
}

function readStored(view: Window): string | null {
  try {
    return view.localStorage.getItem(LANGUAGE_STORAGE_KEY);
  } catch {
    // Storage can be unavailable (private mode, blocked): the browser's language decides.
    return null;
  }
}
