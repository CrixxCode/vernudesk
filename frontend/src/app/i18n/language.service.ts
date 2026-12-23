import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';

import { LANGUAGE_STORAGE_KEY, Language, activeLanguage } from './language';

export interface LanguageOption {
  value: Language;
  /** Each language names itself, so anyone can find theirs: never translated. */
  label: string;
}

export const LANGUAGE_OPTIONS: readonly LanguageOption[] = [
  { value: 'en', label: 'English' },
  { value: 'es', label: 'Español' },
];

/**
 * The language selector's side: `$localize` translates each message once, so a new language is
 * stored and the page reloads (ADR-0012). Forms with unsaved changes warn before leaving, as on
 * any other reload.
 */
@Injectable({ providedIn: 'root' })
export class LanguageService {
  private readonly document = inject(DOCUMENT);

  readonly current: Language = activeLanguage();
  readonly options = LANGUAGE_OPTIONS;

  change(language: Language): void {
    if (language === this.current) {
      return;
    }
    try {
      this.document.defaultView?.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
    } catch {
      // Without storage the choice can't survive the reload; the browser's language stays.
      return;
    }
    this.reload();
  }

  /** Separate so tests can replace it. */
  protected reload(): void {
    this.document.defaultView?.location.reload();
  }
}
