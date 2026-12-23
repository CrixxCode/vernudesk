import { HttpErrorResponse } from '@angular/common/http';

import { activeLanguage } from '../i18n/language';

/** RFC 9457 problem details, as the backend sends them (never with internal traces). */
export interface ProblemDetail {
  status?: number;
  title?: string;
  detail?: string;
}

/** HTTP status of a failed request, or 0 when the server could not be reached. */
export function statusOf(error: unknown): number {
  return error instanceof HttpErrorResponse ? error.status : 0;
}

/**
 * The problem's detail when the server sent one. The backend writes it in English only
 * (ADR-0012), so in another interface language each screen shows its own message instead.
 */
export function detailOf(error: unknown): string | undefined {
  if (activeLanguage() !== 'en') {
    return undefined;
  }
  if (error instanceof HttpErrorResponse && error.error && typeof error.error === 'object') {
    const detail = (error.error as ProblemDetail).detail;
    return typeof detail === 'string' ? detail : undefined;
  }
  return undefined;
}

export const UNREACHABLE_MESSAGE = $localize`We couldn't reach VernuDesk. Check your connection and try again.`;
