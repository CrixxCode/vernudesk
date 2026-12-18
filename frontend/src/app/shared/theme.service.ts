import { DOCUMENT } from '@angular/common';
import { Injectable, inject, signal } from '@angular/core';

export type ThemePreference = 'system' | 'light' | 'dark';

const STORAGE_KEY = 'vd-theme';
const PREFERENCES: readonly ThemePreference[] = ['system', 'light', 'dark'];

/**
 * Light, dark or the system's choice (BRAND_GUIDELINES.md: the three have equal priority).
 * `data-theme` on <html> selects the tokens; without it the system decides. The choice is a
 * display preference kept in this browser only; nothing about the session is stored.
 */
@Injectable({ providedIn: 'root' })
export class ThemeService {
  private readonly document = inject(DOCUMENT);
  private readonly current = signal<ThemePreference>(this.read());

  readonly preference = this.current.asReadonly();

  constructor() {
    this.apply(this.current());
    // With "system", the page follows the OS without a reload; the browser bar follows too.
    this.document.defaultView
      ?.matchMedia?.('(prefers-color-scheme: dark)')
      .addEventListener?.('change', () => this.syncThemeColor());
  }

  set(preference: ThemePreference): void {
    this.current.set(preference);
    this.apply(preference);
    try {
      this.document.defaultView?.localStorage.setItem(STORAGE_KEY, preference);
    } catch {
      // Storage can be unavailable (private mode, blocked): the choice lasts until reload.
    }
  }

  private read(): ThemePreference {
    try {
      const stored = this.document.defaultView?.localStorage.getItem(STORAGE_KEY);
      return PREFERENCES.includes(stored as ThemePreference) ? (stored as ThemePreference) : 'system';
    } catch {
      return 'system';
    }
  }

  private apply(preference: ThemePreference): void {
    const root = this.document.documentElement;
    if (preference === 'system') {
      root.removeAttribute('data-theme');
    } else {
      root.setAttribute('data-theme', preference);
    }
    this.syncThemeColor();
  }

  /** `<meta name="theme-color">` takes the page background, so mobile browser bars match it. */
  private syncThemeColor(): void {
    const view = this.document.defaultView;
    const background = view?.getComputedStyle(this.document.documentElement).getPropertyValue('--vd-bg').trim();
    if (!background) {
      return;
    }
    let meta = this.document.querySelector<HTMLMetaElement>('meta[name="theme-color"]');
    if (!meta) {
      meta = this.document.createElement('meta');
      meta.name = 'theme-color';
      this.document.head.appendChild(meta);
    }
    meta.content = background;
  }
}
