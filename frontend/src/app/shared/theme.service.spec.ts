import { TestBed } from '@angular/core/testing';

import { ThemeService } from './theme.service';

describe('ThemeService', () => {
  const root = document.documentElement;

  beforeEach(() => {
    localStorage.clear();
    root.removeAttribute('data-theme');
  });

  afterEach(() => {
    localStorage.clear();
    root.removeAttribute('data-theme');
  });

  it('gives the browser bar the page background', () => {
    const style = document.createElement('style');
    style.textContent = ':root { --vd-bg: #f8f7ff; } :root[data-theme="dark"] { --vd-bg: #0c0d12; }';
    document.head.appendChild(style);
    try {
      const theme = TestBed.inject(ThemeService);
      const meta = () => document.querySelector<HTMLMetaElement>('meta[name="theme-color"]')?.content;
      expect(meta()).toBe('#f8f7ff');

      theme.set('dark');
      expect(meta()).toBe('#0c0d12');
    } finally {
      style.remove();
      document.querySelector('meta[name="theme-color"]')?.remove();
    }
  });

    it('follows the system when nothing was chosen', () => {
    const theme = TestBed.inject(ThemeService);

    expect(theme.preference()).toBe('system');
    expect(root.hasAttribute('data-theme')).toBe(false);
  });

  it('applies and remembers a choice, and forgets it when going back to the system', () => {
    const theme = TestBed.inject(ThemeService);

    theme.set('dark');
    expect(root.getAttribute('data-theme')).toBe('dark');
    expect(localStorage.getItem('vd-theme')).toBe('dark');

    theme.set('system');
    expect(root.hasAttribute('data-theme')).toBe(false);
    expect(localStorage.getItem('vd-theme')).toBe('system');
  });

  it('restores the stored choice and ignores unknown values', () => {
    localStorage.setItem('vd-theme', 'light');
    expect(TestBed.inject(ThemeService).preference()).toBe('light');
    expect(root.getAttribute('data-theme')).toBe('light');

    TestBed.resetTestingModule();
    root.removeAttribute('data-theme');
    localStorage.setItem('vd-theme', 'sepia');
    expect(TestBed.inject(ThemeService).preference()).toBe('system');
    expect(root.hasAttribute('data-theme')).toBe(false);
  });
});
