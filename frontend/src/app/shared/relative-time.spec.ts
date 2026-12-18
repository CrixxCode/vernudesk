import { relativeTime } from './relative-time';

describe('relativeTime', () => {
  const now = Date.parse('2026-12-18T10:00:00Z');

  it('uses days, hours or minutes, whichever is largest', () => {
    expect(relativeTime('2026-12-25T10:00:00Z', now)).toBe('in 7 days');
    expect(relativeTime('2026-12-25T07:00:00Z', now)).toBe('in 7 days');
    expect(relativeTime('2026-12-17T10:00:00Z', now)).toBe('yesterday');
    expect(relativeTime('2026-12-18T13:00:00Z', now)).toBe('in 3 hours');
    expect(relativeTime('2026-12-18T09:45:00Z', now)).toBe('15 minutes ago');
  });

  it('handles moments and invalid dates', () => {
    expect(relativeTime('2026-12-18T10:00:20Z', now)).toBe('in a moment');
    expect(relativeTime('2026-12-18T09:59:50Z', now)).toBe('just now');
    expect(relativeTime('not a date', now)).toBe('');
  });
});
