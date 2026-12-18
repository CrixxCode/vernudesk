const UNITS: readonly [Intl.RelativeTimeFormatUnit, number][] = [
  ['day', 86_400_000],
  ['hour', 3_600_000],
  ['minute', 60_000],
];

/**
 * "in 7 days", "yesterday", "in 3 hours": easier to read in a table than a date. Pages keep the
 * exact date in a tooltip. Interface texts are in English for now, like the rest of the app.
 */
export function relativeTime(iso: string, now: number = Date.now()): string {
  const difference = new Date(iso).getTime() - now;
  if (Number.isNaN(difference)) {
    return '';
  }
  const format = new Intl.RelativeTimeFormat('en', { numeric: 'auto' });
  for (const [unit, milliseconds] of UNITS) {
    if (Math.abs(difference) >= milliseconds) {
      return format.format(Math.round(difference / milliseconds), unit);
    }
  }
  return difference >= 0 ? 'in a moment' : 'just now';
}
