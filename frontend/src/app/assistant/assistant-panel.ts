import { HttpErrorResponse } from '@angular/common/http';
import { Tab, TabContent, TabList, TabPanel, Tabs } from '@angular/aria/tabs';
import { ChangeDetectionStrategy, Component, ElementRef, computed, effect, inject, input, output, signal, untracked, viewChild } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { RouterLink } from '@angular/router';

import { activeLocale } from '../i18n/language';
import { LanguageService } from '../i18n/language.service';
import { DocumentTypeIcon } from '../knowledge/knowledge-badges';
import { AccountOrganization } from '../organizations/organizations.service';
import { capabilitiesOf } from '../shell/navigation';
import { Icon } from '../shared/icon';
import { statusOf } from '../shared/problem';
import {
  AnswerBlock,
  LimitMessage,
  answerBlocks,
  evidenceSummary,
  filterConversations,
  groupConversations,
  historyGroupLabel,
  isAssistantLimit,
  limitMessage,
  questionLength,
  questionsLabel,
  relativeTime,
  retryWhen,
  sourceLocation,
  sourceName,
  tabLabel,
} from './assistant-rules';
import {
  AnswerSource,
  AssistantService,
  AvailableSource,
  ConversationDetail,
  ConversationSummary,
  ConversationTurn,
  HISTORY_TURNS,
  MAX_QUESTION_LENGTH,
} from './assistant.service';

/** From 800 characters the box shows how many are left. */
const COUNT_FROM = 800;
const BOX_MAX_HEIGHT = 132;

type ExchangeState =
  | 'loading'
  | 'answered'
  | 'conversation'
  | 'no-evidence'
  | 'limited'
  | 'unavailable'
  | 'forbidden'
  | 'gone'
  | 'invalid'
  | 'full'
  | 'conversation-gone';

/** The states of a turn that the assistant answered, which go back to it as the conversation. */
const FINISHED: ReadonlySet<ExchangeState> = new Set(['answered', 'conversation', 'no-evidence']);

/** One question of the conversation and what came back, as shown; the server keeps the finished ones. */
interface Exchange {
  id: number;
  question: string;
  state: ExchangeState;
  /** The answer's text as the server sent it; null without one. */
  answer: string | null;
  blocks: AnswerBlock[];
  sources: AnswerSource[];
  limit: LimitMessage | null;
}

/**
 * The assistant panel, in the second canvas of the shell (VD-S4-08, disposition "Evidence" in
 * docs/design/assistant/direction-approved.md, as a thread since VD-S5-12: direction A of
 * docs/design/assistant-thread/). Each question and its answer follow the previous ones; under
 * each answer, its passages, one tab per source, which the citations in the text also select. The
 * evidence of the newest answer is open and that of the older ones folds into one line. Replies
 * to greetings come without sources, and a line shows where the conversation the assistant still
 * sees begins.
 *
 * The server saves each finished turn in the account's conversation (VD-S5-13, ADR-0015, direction
 * A of docs/design/assistant-history/): "Conversations" in the header swaps the thread for the
 * list of saved conversations, to search, open or delete them, and an opened one continues where
 * it was left. Its sources are those the account may read now; the others say they are no longer
 * available.
 *
 * Everything that matters is decided by the server: whether the role may ask, which documents
 * are searched, the limits, which citations are valid and which conversations are the account's.
 * The panel sends the question, the interface language and the id of the conversation it
 * continues, and shows what comes back. Nothing is kept in the browser's storage.
 */
@Component({
  selector: 'vd-assistant-panel',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [NgTemplateOutlet, RouterLink, Icon, DocumentTypeIcon, Tabs, TabList, Tab, TabPanel, TabContent],
  host: { class: 'flex min-h-0 flex-1 flex-col' },
  templateUrl: './assistant-panel.html',
})
export class AssistantPanel {
  readonly organization = input.required<AccountOrganization>();
  /** The close button: the shell closes the panel and moves the focus back. */
  readonly closed = output<void>();
  /** A link of the panel was followed: on a phone, where the panel covers the page, the shell closes it. */
  readonly navigated = output<void>();

  private readonly assistant = inject(AssistantService);
  private readonly language = inject(LanguageService);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly body = viewChild<ElementRef<HTMLElement>>('body');
  private readonly box = viewChild<ElementRef<HTMLTextAreaElement>>('box');
  private nextId = 1;
  /** Bumped by every reset, so that a late answer of an earlier conversation is dropped. */
  private epoch = 0;

  protected readonly maxLength = MAX_QUESTION_LENGTH;
  protected readonly exchanges = signal<Exchange[]>([]);
  /** The answers whose evidence is open: the newest, and those the reader opened. */
  protected readonly expanded = signal<ReadonlySet<number>>(new Set());
  /** The selected source's tab (`source-<number>`) of each answer; its first source otherwise. */
  private readonly tabs = signal<ReadonlyMap<number, string>>(new Map());
  protected readonly draft = signal('');
  /** Set when sending a question that is too long; cleared once it fits again. */
  protected readonly tooLong = signal(false);
  /** Read by screen readers when an answer arrives; the panel never moves the focus to it. */
  protected readonly announcement = signal('');

  /** The thread, or the list of saved conversations in its place. */
  protected readonly view = signal<'thread' | 'list'>('thread');
  /** The saved conversation the thread continues; null until the first answer of a new one. */
  private readonly conversationId = signal<string | null>(null);
  /** When the opened conversation's last message was, while nothing new was asked in it. */
  protected readonly resumedAt = signal<string | null>(null);
  protected readonly listState = signal<'loading' | 'ready' | 'error'>('loading');
  protected readonly summaries = signal<ConversationSummary[]>([]);
  protected readonly query = signal('');
  /** The conversation whose deletion is being confirmed, or 'all'. */
  protected readonly confirming = signal<string | null>(null);
  /** A request that changes the list (open, delete) is on its way. */
  protected readonly working = signal(false);
  /** Opening a conversation failed for a reason other than its absence. */
  protected readonly openFailed = signal(false);
  protected readonly shown = computed(() => filterConversations(this.summaries(), this.query()));
  protected readonly groups = computed(() => groupConversations(this.shown(), new Date()));
  protected readonly currentId = this.conversationId.asReadonly();

  protected readonly busy = computed(() => this.exchanges().some((exchange) => exchange.state === 'loading'));
  private readonly finished = computed(() => this.exchanges().filter((exchange) => FINISHED.has(exchange.state)));
  /** The first turn the assistant still sees: the server sends the newest finished ones with the next question (ADR-0014). */
  protected readonly memoryStart = computed(() => {
    const finished = this.finished();
    return finished.length > HISTORY_TURNS ? finished[finished.length - HISTORY_TURNS].id : null;
  });
  protected readonly staff = computed(() => capabilitiesOf(this.organization().role).readInternalKnowledge);
  protected readonly length = computed(() => questionLength(this.draft()));
  protected readonly overLimit = computed(() => this.length() > MAX_QUESTION_LENGTH);
  protected readonly showCount = computed(() => this.tooLong() || this.length() > COUNT_FROM);
  protected readonly placeholder = computed(() =>
    this.exchanges().length > 0 ? $localize`Ask another question…` : $localize`Ask a question…`,
  );
  protected readonly locale = activeLocale();
  /** The count in the reader's number format ("1,001" or "1.001"). */
  protected readonly lengthText = computed(() => new Intl.NumberFormat(this.locale).format(this.length()));

  protected readonly tabLabel = tabLabel;
  protected readonly sourceName = sourceName;
  protected readonly sourceLocation = sourceLocation;
  protected readonly evidenceSummary = evidenceSummary;
  protected readonly historyGroupLabel = historyGroupLabel;
  protected readonly questionsLabel = questionsLabel;

  constructor() {
    // Another organization starts another session: nothing of the previous one is shown.
    effect(() => {
      this.organization().id;
      untracked(() => this.reset());
    });
  }

  /** The shell focuses the question box when the panel opens; in the list, its first control. */
  focusBox(): void {
    if (this.view() === 'list') {
      this.focus('#vd-history-back');
      return;
    }
    this.box()?.nativeElement.focus({ preventScroll: true });
  }

  protected tabValue(source: AnswerSource): string {
    return `source-${source.number}`;
  }

  /** The source with its document, or null when it is no longer available. */
  protected found(source: AnswerSource): AvailableSource | null {
    return source.available ? source : null;
  }

  protected documentLink(source: AvailableSource): string[] {
    return ['/o', this.organization().id, 'knowledge', source.documentId];
  }

  /** "2 hours ago · 3 questions". */
  protected conversationMeta(conversation: ConversationSummary): string {
    return `${this.ago(conversation.lastMessageAt)} · ${questionsLabel(conversation.turnCount)}`;
  }

  protected deleteLabel(conversation: ConversationSummary): string {
    return $localize`Delete “${conversation.title}:title:”`;
  }

  protected ago(at: string): string {
    return relativeTime(new Date(at), new Date(), this.locale);
  }

  /** "Conversations": the list replaces the thread, which stays as it was behind it. */
  protected showList(): void {
    this.view.set('list');
    this.query.set('');
    this.confirming.set(null);
    this.openFailed.set(false);
    this.focus('#vd-history-back');
    void this.loadList();
  }

  protected backToThread(): void {
    this.view.set('thread');
    this.confirming.set(null);
    this.focus('#vd-assistant-history');
  }

  /** Escape in the list goes back to the thread, after cancelling a confirmation; the panel stays open. */
  protected onListKeydown(event: KeyboardEvent): void {
    if (event.key !== 'Escape' || event.defaultPrevented) {
      return;
    }
    event.stopPropagation();
    if (this.confirming()) {
      this.cancelDelete();
    } else {
      this.backToThread();
    }
  }

  protected onSearch(value: string): void {
    this.query.set(value);
    this.confirming.set(null);
  }

  protected clearSearch(event?: Event): void {
    if (event && !this.query()) {
      return;
    }
    event?.preventDefault();
    event?.stopPropagation();
    this.query.set('');
    this.focus('#vd-history-search');
  }

  protected async loadList(): Promise<void> {
    const organizationId = this.organization().id;
    const epoch = this.epoch;
    this.listState.set('loading');
    try {
      const list = await this.assistant.conversations(organizationId);
      if (epoch !== this.epoch) {
        return;
      }
      this.summaries.set(list);
      this.listState.set('ready');
      // The search box (or the empty state's button) once the list is there, unless the reader moved on.
      if (this.view() === 'list' && this.focusIsOn('#vd-history-back')) {
        this.focus(list.length > 0 ? '#vd-history-search' : '#vd-history-start');
      }
    } catch {
      if (epoch === this.epoch) {
        this.listState.set('error');
      }
    }
  }

  /** Opens a saved conversation in the thread, where it continues. */
  protected async openConversation(summary: ConversationSummary): Promise<void> {
    if (this.working()) {
      return;
    }
    if (summary.id === this.conversationId()) {
      this.backToThread();
      return;
    }
    const organizationId = this.organization().id;
    const epoch = this.epoch;
    this.working.set(true);
    this.openFailed.set(false);
    try {
      const detail = await this.assistant.conversation(organizationId, summary.id);
      if (epoch !== this.epoch) {
        return;
      }
      this.resume(detail);
    } catch (error) {
      if (epoch !== this.epoch) {
        return;
      }
      if (statusOf(error) === 404) {
        this.summaries.update((list) => list.filter((item) => item.id !== summary.id));
        this.announcement.set($localize`That conversation isn't available anymore.`);
      } else {
        this.openFailed.set(true);
      }
    } finally {
      this.working.set(false);
    }
  }

  protected askDelete(id: string): void {
    this.confirming.set(id);
    this.focus('#vd-history-cancel');
  }

  protected cancelDelete(): void {
    const id = this.confirming();
    this.confirming.set(null);
    this.focus(id === 'all' ? '#vd-history-delete-all' : `[data-delete="${id}"]`);
  }

  protected async confirmDelete(): Promise<void> {
    const id = this.confirming();
    if (!id || this.working()) {
      return;
    }
    const organizationId = this.organization().id;
    const epoch = this.epoch;
    const ids = this.shown().map((item) => item.id);
    const at = ids.indexOf(id);
    this.working.set(true);
    try {
      if (id === 'all') {
        await this.assistant.deleteConversations(organizationId);
      } else {
        await this.assistant.deleteConversation(organizationId, id);
      }
    } catch (error) {
      // Already gone is what was asked; anything else leaves the list as it was.
      if (id === 'all' || statusOf(error) !== 404) {
        if (epoch === this.epoch) {
          this.working.set(false);
          this.announcement.set($localize`The conversation couldn't be deleted. Try again.`);
        }
        return;
      }
    }
    if (epoch !== this.epoch) {
      return;
    }
    this.working.set(false);
    this.confirming.set(null);
    if (id === 'all' || id === this.conversationId()) {
      this.clearConversation();
    }
    this.summaries.update((list) => (id === 'all' ? [] : list.filter((item) => item.id !== id)));
    this.announcement.set(id === 'all' ? $localize`All conversations deleted.` : $localize`Conversation deleted.`);
    // The focus goes to the row that took its place, or to the search, or to the empty state.
    const next = this.shown()[Math.min(Math.max(at, 0), this.shown().length - 1)];
    this.focus(next ? `[data-open="${next.id}"]` : this.summaries().length > 0 ? '#vd-history-search' : '#vd-history-start');
  }

  protected sourceFor(exchange: Exchange, number: number): AnswerSource | undefined {
    return exchange.sources.find((source) => source.number === number);
  }

  protected tabOf(exchange: Exchange): string | undefined {
    return this.tabs().get(exchange.id) ?? (exchange.sources[0] ? this.tabValue(exchange.sources[0]) : undefined);
  }

  protected setTab(exchange: Exchange, value: string | undefined): void {
    if (value) {
      this.tabs.update((tabs) => new Map(tabs).set(exchange.id, value));
    }
  }

  protected isOpen(exchange: Exchange): boolean {
    return this.expanded().has(exchange.id);
  }

  /** The line of an answer's evidence opens or folds its passages. */
  protected toggleEvidence(exchange: Exchange): void {
    this.expanded.update((open) => {
      const next = new Set(open);
      if (!next.delete(exchange.id)) {
        next.add(exchange.id);
      }
      return next;
    });
  }

  /** "New conversation": the next question starts another one; the earlier stays in the history, and a question being written stays. */
  protected newConversation(): void {
    this.clearConversation();
    this.view.set('thread');
    this.announcement.set($localize`New conversation started.`);
    setTimeout(() => this.focusBox());
  }

  protected onInput(event: Event): void {
    const box = event.target as HTMLTextAreaElement;
    this.draft.set(box.value);
    if (this.tooLong() && !this.overLimit()) {
      this.tooLong.set(false);
    }
    this.fitBox(box);
  }

  /** Enter sends and Shift+Enter adds a line, as in any chat box; an IME composition is left alone. */
  protected onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) {
      event.preventDefault();
      this.send();
    }
  }

  protected send(event?: Event): void {
    event?.preventDefault();
    const question = this.draft().trim();
    if (!question || this.busy()) {
      return;
    }
    if (questionLength(question) > MAX_QUESTION_LENGTH) {
      this.tooLong.set(true);
      return;
    }
    this.draft.set('');
    const box = this.box()?.nativeElement;
    if (box) {
      box.value = '';
      this.fitBox(box);
    }
    void this.ask(question);
  }

  /** "Try again" asks the same question in place of the one that failed. */
  protected retry(exchange: Exchange): void {
    if (this.busy()) {
      return;
    }
    this.exchanges.update((list) => list.filter((item) => item.id !== exchange.id));
    void this.ask(exchange.question);
  }

  /** A citation opens its answer's evidence, selects its source's tab and brings the passage into view. */
  protected selectSource(exchange: Exchange, source: AnswerSource): void {
    this.setTab(exchange, this.tabValue(source));
    this.expanded.update((open) => new Set(open).add(exchange.id));
    setTimeout(() => {
      const panel = this.body()?.nativeElement.querySelector<HTMLElement>(`#vd-evidence-${exchange.id} .vd-evidence-panel:not([inert])`);
      panel?.scrollIntoView?.({ block: 'nearest' });
      flash(panel);
    });
  }

  private async ask(question: string): Promise<void> {
    const organization = this.organization();
    const conversationId = this.conversationId();
    const epoch = this.epoch;
    const exchange: Exchange = { id: this.nextId++, question, state: 'loading', answer: null, blocks: [], sources: [], limit: null };
    this.exchanges.update((list) => [...list, exchange]);
    this.announcement.set('');
    this.scrollTo(exchange);

    let settled: Exchange;
    try {
      const answer = await this.assistant.ask(organization.id, question, this.language.current, conversationId);
      if (epoch === this.epoch) {
        this.conversationId.set(answer.conversationId);
        this.resumedAt.set(null);
      }
      if (answer.outcome === 'ANSWERED' && answer.answer && answer.sources.length > 0) {
        settled = {
          ...exchange,
          state: 'answered',
          answer: answer.answer,
          blocks: answerBlocks(answer.answer, new Set(answer.sources.map((source) => source.number))),
          sources: answer.sources,
        };
      } else if (answer.outcome === 'CONVERSATION' && answer.answer) {
        settled = { ...exchange, state: 'conversation', answer: answer.answer, blocks: answerBlocks(answer.answer, new Set()) };
      } else {
        settled = { ...exchange, state: 'no-evidence' };
      }
    } catch (error) {
      settled = this.failed(exchange, error, organization.name, conversationId !== null);
    }

    // A reset (another organization, a new conversation) while waiting drops the answer.
    if (!this.exchanges().some((item) => item.id === exchange.id)) {
      return;
    }
    this.exchanges.update((list) => list.map((item) => (item.id === exchange.id ? settled : item)));
    if (settled.state === 'answered') {
      // The newest evidence opens and the older ones fold, so the thread stays short.
      this.expanded.set(new Set([settled.id]));
    }
    this.announcement.set(this.announce(settled));
  }

  private failed(exchange: Exchange, error: unknown, organizationName: string, continuing: boolean): Exchange {
    const status = statusOf(error);
    if (status === 409) {
      return { ...exchange, state: 'full' };
    }
    if (status === 404 && continuing) {
      // The conversation was deleted, expired or is hidden now; the organization may well be there.
      return { ...exchange, state: 'conversation-gone' };
    }
    if (status === 429) {
      const problem = error instanceof HttpErrorResponse && error.error && typeof error.error === 'object' ? (error.error as Record<string, unknown>) : {};
      const limit = isAssistantLimit(problem['limit']) ? problem['limit'] : null;
      const retryAt = typeof problem['retryAt'] === 'string' ? new Date(problem['retryAt']) : null;
      const when = retryAt && !Number.isNaN(retryAt.getTime()) ? retryWhen(retryAt, new Date(), this.locale) : null;
      return { ...exchange, state: 'limited', limit: limitMessage(limit, organizationName, when) };
    }
    const state: ExchangeState = status === 403 ? 'forbidden' : status === 404 ? 'gone' : status === 400 ? 'invalid' : 'unavailable';
    return { ...exchange, state };
  }

  private announce(exchange: Exchange): string {
    switch (exchange.state) {
      case 'answered':
        return exchange.sources.length === 1
          ? $localize`Answer ready, with 1 source.`
          : $localize`Answer ready, with ${exchange.sources.length}:count: sources.`;
      case 'conversation':
        return $localize`Answer ready.`;
      case 'no-evidence':
        return $localize`No answer found in the knowledge you can read.`;
      case 'limited':
        return exchange.limit?.title ?? '';
      case 'full':
        return $localize`This conversation is full.`;
      default:
        return $localize`The question couldn't be answered.`;
    }
  }

  /** A new turn starts at the top of the thread's view, so its question and answer read together. */
  private scrollTo(exchange: Exchange): void {
    setTimeout(() => {
      this.body()
        ?.nativeElement.querySelector<HTMLElement>(`[data-turn="${exchange.id}"]`)
        ?.scrollIntoView?.({ block: 'start' });
    });
  }

  private clearConversation(): void {
    this.epoch++;
    this.exchanges.set([]);
    this.expanded.set(new Set());
    this.tabs.set(new Map());
    this.conversationId.set(null);
    this.resumedAt.set(null);
  }

  private reset(): void {
    this.clearConversation();
    this.draft.set('');
    this.tooLong.set(false);
    this.announcement.set('');
    this.view.set('thread');
    this.summaries.set([]);
    this.listState.set('loading');
    this.query.set('');
    this.confirming.set(null);
    this.working.set(false);
    this.openFailed.set(false);
  }

  /** The saved turns become the thread; the newest evidence opens, and the box waits for the next question. */
  private resume(detail: ConversationDetail): void {
    this.clearConversation();
    const exchanges = detail.turns.map((turn) => this.exchangeOf(turn));
    this.exchanges.set(exchanges);
    this.conversationId.set(detail.id);
    this.resumedAt.set(detail.lastMessageAt);
    const lastAnswered = [...exchanges].reverse().find((exchange) => exchange.state === 'answered');
    this.expanded.set(new Set(lastAnswered ? [lastAnswered.id] : []));
    this.view.set('thread');
    this.announcement.set($localize`Opened “${detail.title}:title:”.`);
    setTimeout(() => {
      const last = exchanges.at(-1);
      if (last) {
        this.body()?.nativeElement.querySelector<HTMLElement>(`[data-turn="${last.id}"]`)?.scrollIntoView?.({ block: 'start' });
      }
      this.focusBox();
    });
  }

  private exchangeOf(turn: ConversationTurn): Exchange {
    const base: Exchange = { id: this.nextId++, question: turn.question, state: 'no-evidence', answer: null, blocks: [], sources: [], limit: null };
    if (turn.outcome === 'ANSWERED' && turn.answer && turn.sources.length > 0) {
      return {
        ...base,
        state: 'answered',
        answer: turn.answer,
        blocks: answerBlocks(turn.answer, new Set(turn.sources.map((source) => source.number))),
        sources: turn.sources,
      };
    }
    if (turn.outcome === 'CONVERSATION' && turn.answer) {
      return { ...base, state: 'conversation', answer: turn.answer, blocks: answerBlocks(turn.answer, new Set()) };
    }
    return base;
  }

  /** Moves the focus once the view shows the element. */
  private focus(selector: string): void {
    setTimeout(() => this.host.nativeElement.querySelector<HTMLElement>(selector)?.focus({ preventScroll: false }));
  }

  private focusIsOn(selector: string): boolean {
    const active = this.host.nativeElement.ownerDocument.activeElement;
    return !active || active === this.host.nativeElement.ownerDocument.body || !!active.closest?.(selector);
  }

  /** The box grows with the question up to a few lines, then scrolls. */
  private fitBox(box: HTMLTextAreaElement): void {
    box.style.height = 'auto';
    if (box.scrollHeight > 0) {
      box.style.height = `${Math.min(box.scrollHeight, BOX_MAX_HEIGHT)}px`;
    }
  }
}

/**
 * A brief tint on the passage a citation selected, so the eye finds it (a color change only, so it
 * stays with reduced motion). WAAPI, because the same passage can be chosen twice in a row.
 */
function flash(element: HTMLElement | null | undefined): void {
  if (!element || typeof element.animate !== 'function') {
    return;
  }
  // Resolved values: keyframes with var() are not animated the same way in every browser.
  const tokens = getComputedStyle(element);
  const from = tokens.getPropertyValue('--vd-accent-subtle').trim();
  const to = tokens.backgroundColor;
  if (!from) {
    return;
  }
  element.animate([{ backgroundColor: from }, { backgroundColor: to }], {
    duration: 700,
    easing: 'cubic-bezier(0.23, 1, 0.32, 1)',
  });
}
