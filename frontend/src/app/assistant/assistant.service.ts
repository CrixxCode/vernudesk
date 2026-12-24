import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { Language } from '../i18n/language';

export type AnswerOutcome = 'ANSWERED' | 'NO_EVIDENCE' | 'CONVERSATION';
export type SourceType = 'ARTICLE' | 'PDF';

/**
 * An excerpt the answer cites, which the account may read. `number` is the one its citations use
 * (`[2]`); numbers of excerpts the answer did not cite are skipped, so they need not be 1, 2, 3.
 */
export interface AvailableSource {
  number: number;
  available: true;
  documentId: string;
  documentTitle: string;
  sourceType: SourceType;
  /** The page of a PDF; null for an article. */
  pageNumber: number | null;
  excerpt: string;
}

/**
 * A source of a saved answer that the account can't read now: its document was changed,
 * unpublished or made internal, or the account's role changed (VD-S5-13). Only its number is left.
 */
export interface UnavailableSource {
  number: number;
  available: false;
}

export type AnswerSource = AvailableSource | UnavailableSource;

/**
 * `answer` is null and `sources` empty when the outcome is NO_EVIDENCE. A CONVERSATION answer (a
 * reply to a greeting or thanks) has text but no sources. `conversationId` is the saved
 * conversation the question went into, to send with the next one.
 */
export interface AssistantAnswer {
  outcome: AnswerOutcome;
  answer: string | null;
  sources: AvailableSource[];
  conversationId: string;
}

/** A saved conversation in the list: its title is its first question; `turnCount` counts its questions. */
export interface ConversationSummary {
  id: string;
  title: string;
  turnCount: number;
  createdAt: string;
  lastMessageAt: string;
}

/** A saved question and its answer, with its sources as the account may read them now. */
export interface ConversationTurn {
  position: number;
  question: string;
  outcome: AnswerOutcome;
  answer: string | null;
  createdAt: string;
  sources: AnswerSource[];
}

export interface ConversationDetail {
  id: string;
  title: string;
  createdAt: string;
  lastMessageAt: string;
  turns: ConversationTurn[];
}

/** Which limit a 429 reached (`limit` in the problem details). */
export type AssistantLimit = 'MEMBER_DAILY' | 'ORGANIZATION_DAILY' | 'GLOBAL_MINUTE' | 'GLOBAL_DAILY';

/** Same rule as the server: at most 1000 characters (code points) once trimmed. */
export const MAX_QUESTION_LENGTH = 1000;

/** The most earlier turns the server sends with a question (ADR-0014). */
export const HISTORY_TURNS = 4;

/** The most questions of a conversation (ADR-0015); the server answers 409 beyond. */
export const MAX_CONVERSATION_TURNS = 100;

/** Days a conversation is kept after its last message (ADR-0015). */
export const RETENTION_DAYS = 30;

/**
 * The assistant of one organization (VD-S4-04 to VD-S4-06, VD-S5-12, VD-S5-13). The server
 * decides everything: who may ask, which documents are searched for the role, the limits, which
 * citations are valid, and which saved conversations and sources the account may see. The client
 * sends the question, the interface language the answer should be written in and the id of the
 * conversation it continues; the server reads that conversation's last turns itself.
 */
@Injectable({ providedIn: 'root' })
export class AssistantService {
  private readonly http = inject(HttpClient);

  /** @param conversationId the conversation to continue, or null to start a new one */
  ask(organizationId: string, question: string, language: Language, conversationId: string | null = null): Promise<AssistantAnswer> {
    return firstValueFrom(
      this.http.post<AssistantAnswer>(`${base(organizationId)}/questions`, {
        question,
        language,
        ...(conversationId ? { conversationId } : {}),
      }),
    );
  }

  /** The account's conversations in the organization, the latest first. */
  conversations(organizationId: string): Promise<ConversationSummary[]> {
    return firstValueFrom(this.http.get<ConversationSummary[]>(`${base(organizationId)}/conversations`));
  }

  conversation(organizationId: string, conversationId: string): Promise<ConversationDetail> {
    return firstValueFrom(
      this.http.get<ConversationDetail>(`${base(organizationId)}/conversations/${encodeURIComponent(conversationId)}`),
    );
  }

  deleteConversation(organizationId: string, conversationId: string): Promise<void> {
    return firstValueFrom(
      this.http.delete<void>(`${base(organizationId)}/conversations/${encodeURIComponent(conversationId)}`),
    );
  }

  deleteConversations(organizationId: string): Promise<void> {
    return firstValueFrom(this.http.delete<void>(`${base(organizationId)}/conversations`));
  }
}

function base(organizationId: string): string {
  return `/api/organizations/${encodeURIComponent(organizationId)}/assistant`;
}
