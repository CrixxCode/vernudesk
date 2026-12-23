import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { Language } from '../i18n/language';

export type AnswerOutcome = 'ANSWERED' | 'NO_EVIDENCE';
export type SourceType = 'ARTICLE' | 'PDF';

/**
 * An excerpt the answer cites, which the account may read. `number` is the one its citations use
 * (`[2]`); numbers of excerpts the answer did not cite are skipped, so they need not be 1, 2, 3.
 */
export interface AnswerSource {
  number: number;
  documentId: string;
  documentTitle: string;
  sourceType: SourceType;
  /** The page of a PDF; null for an article. */
  pageNumber: number | null;
  excerpt: string;
}

/** `answer` is null and `sources` empty when the outcome is NO_EVIDENCE. */
export interface AssistantAnswer {
  outcome: AnswerOutcome;
  answer: string | null;
  sources: AnswerSource[];
}

/** Which limit a 429 reached (`limit` in the problem details). */
export type AssistantLimit = 'MEMBER_DAILY' | 'ORGANIZATION_DAILY' | 'GLOBAL_MINUTE' | 'GLOBAL_DAILY';

/** Same rule as the server: at most 1000 characters (code points) once trimmed. */
export const MAX_QUESTION_LENGTH = 1000;

/**
 * The assistant of one organization (VD-S4-04 to VD-S4-06). The server decides everything: who
 * may ask, which documents are searched for the role, the limits and which citations are valid.
 * The client only sends the question and the interface language the answer should be written in.
 */
@Injectable({ providedIn: 'root' })
export class AssistantService {
  private readonly http = inject(HttpClient);

  ask(organizationId: string, question: string, language: Language): Promise<AssistantAnswer> {
    return firstValueFrom(
      this.http.post<AssistantAnswer>(`/api/organizations/${encodeURIComponent(organizationId)}/assistant/questions`, {
        question,
        language,
      }),
    );
  }
}
