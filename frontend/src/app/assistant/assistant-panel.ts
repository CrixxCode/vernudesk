import { HttpErrorResponse } from '@angular/common/http';
import { Menu, MenuItem, MenuTrigger } from '@angular/aria/menu';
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
  isAssistantLimit,
  limitMessage,
  questionLength,
  retryWhen,
  sourceLocation,
  sourceName,
  tabLabel,
} from './assistant-rules';
import { AnswerSource, AssistantService, MAX_QUESTION_LENGTH } from './assistant.service';

/** From 800 characters the box shows how many are left. */
const COUNT_FROM = 800;
const BOX_MAX_HEIGHT = 132;

type ExchangeState = 'loading' | 'answered' | 'no-evidence' | 'limited' | 'unavailable' | 'forbidden' | 'gone' | 'invalid';

/** One question of the session and what came back. Kept in memory only, never stored. */
interface Exchange {
  id: number;
  question: string;
  state: ExchangeState;
  blocks: AnswerBlock[];
  sources: AnswerSource[];
  limit: LimitMessage | null;
}

/**
 * The assistant panel, in the second canvas of the shell (VD-S4-08, disposition "Evidence" in
 * docs/design/assistant/direction-approved.md). One question at a time, as the server answers
 * them: the answer on top and, under it, the passages it cites, one tab per source, which the
 * citations in the text also select. Earlier questions of the session are in a menu.
 *
 * Everything that matters is decided by the server: whether the role may ask, which documents
 * are searched, the limits and which citations are valid. The panel sends the question and the
 * interface language, and shows what comes back. The session lives in this component: it goes
 * with a reload or another organization, and nothing is kept in the browser's storage.
 */
@Component({
  selector: 'vd-assistant-panel',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [NgTemplateOutlet, RouterLink, Icon, DocumentTypeIcon, Menu, MenuItem, MenuTrigger, Tabs, TabList, Tab, TabPanel, TabContent],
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
  private readonly body = viewChild<ElementRef<HTMLElement>>('body');
  private readonly box = viewChild<ElementRef<HTMLTextAreaElement>>('box');
  private nextId = 1;

  protected readonly maxLength = MAX_QUESTION_LENGTH;
  protected readonly exchanges = signal<Exchange[]>([]);
  protected readonly activeId = signal<number | null>(null);
  /** The selected source's tab (`source-<number>`). */
  protected readonly selectedTab = signal<string | undefined>(undefined);
  protected readonly draft = signal('');
  /** Set when sending a question that is too long; cleared once it fits again. */
  protected readonly tooLong = signal(false);
  /** Read by screen readers when an answer arrives; the panel never moves the focus to it. */
  protected readonly announcement = signal('');

  protected readonly current = computed(() => this.exchanges().find((exchange) => exchange.id === this.activeId()) ?? null);
  protected readonly busy = computed(() => this.exchanges().some((exchange) => exchange.state === 'loading'));
  /** Most recent first, for the menu of earlier questions. */
  protected readonly recent = computed(() => [...this.exchanges()].reverse());
  protected readonly staff = computed(() => capabilitiesOf(this.organization().role).readInternalKnowledge);
  protected readonly length = computed(() => questionLength(this.draft()));
  protected readonly overLimit = computed(() => this.length() > MAX_QUESTION_LENGTH);
  protected readonly showCount = computed(() => this.tooLong() || this.length() > COUNT_FROM);
  protected readonly locale = activeLocale();
  /** The count in the reader's number format ("1,001" or "1.001"). */
  protected readonly lengthText = computed(() => new Intl.NumberFormat(this.locale).format(this.length()));

  protected readonly tabLabel = tabLabel;
  protected readonly sourceName = sourceName;
  protected readonly sourceLocation = sourceLocation;
  protected readonly evidenceSummary = evidenceSummary;

  constructor() {
    // Another organization starts another session: nothing of the previous one is shown.
    effect(() => {
      this.organization().id;
      untracked(() => this.reset());
    });
  }

  /** The shell focuses the question box when the panel opens. */
  focusBox(): void {
    this.box()?.nativeElement.focus({ preventScroll: true });
  }

  protected tabValue(source: AnswerSource): string {
    return `source-${source.number}`;
  }

  protected documentLink(source: AnswerSource): string[] {
    return ['/o', this.organization().id, 'knowledge', source.documentId];
  }

  protected sourceFor(exchange: Exchange, number: number): AnswerSource | undefined {
    return exchange.sources.find((source) => source.number === number);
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

  /** A question chosen in the menu of earlier questions. */
  protected show(value: unknown): void {
    const exchange = this.exchanges().find((item) => item.id === value);
    if (exchange) {
      this.open(exchange);
    }
  }

  /** A citation in the answer selects its source's tab and brings the passage into view. */
  protected selectSource(source: AnswerSource): void {
    this.selectedTab.set(this.tabValue(source));
    setTimeout(() => {
      const panel = this.body()?.nativeElement.querySelector<HTMLElement>('.vd-evidence-panel:not([inert])');
      panel?.scrollIntoView?.({ block: 'nearest' });
      flash(panel);
    });
  }

  private async ask(question: string): Promise<void> {
    const organization = this.organization();
    const exchange: Exchange = { id: this.nextId++, question, state: 'loading', blocks: [], sources: [], limit: null };
    this.exchanges.update((list) => [...list, exchange]);
    this.open(exchange);
    this.announcement.set('');

    let settled: Exchange;
    try {
      const answer = await this.assistant.ask(organization.id, question, this.language.current);
      settled =
        answer.outcome === 'ANSWERED' && answer.answer && answer.sources.length > 0
          ? {
              ...exchange,
              state: 'answered',
              blocks: answerBlocks(answer.answer, new Set(answer.sources.map((source) => source.number))),
              sources: answer.sources,
            }
          : { ...exchange, state: 'no-evidence' };
    } catch (error) {
      settled = this.failed(exchange, error, organization.name);
    }

    // A reset (another organization) while waiting drops the answer.
    if (!this.exchanges().some((item) => item.id === exchange.id)) {
      return;
    }
    this.exchanges.update((list) => list.map((item) => (item.id === exchange.id ? settled : item)));
    if (this.activeId() === exchange.id) {
      this.selectedTab.set(settled.sources[0] ? this.tabValue(settled.sources[0]) : undefined);
    }
    this.announcement.set(this.announce(settled));
  }

  private failed(exchange: Exchange, error: unknown, organizationName: string): Exchange {
    const status = statusOf(error);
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
      case 'no-evidence':
        return $localize`No answer found in the knowledge you can read.`;
      case 'limited':
        return exchange.limit?.title ?? '';
      default:
        return $localize`The question couldn't be answered.`;
    }
  }

  private open(exchange: Exchange): void {
    this.activeId.set(exchange.id);
    this.selectedTab.set(exchange.sources[0] ? this.tabValue(exchange.sources[0]) : undefined);
    const body = this.body()?.nativeElement;
    if (body) {
      body.scrollTop = 0;
    }
  }

  private reset(): void {
    this.exchanges.set([]);
    this.activeId.set(null);
    this.selectedTab.set(undefined);
    this.draft.set('');
    this.tooLong.set(false);
    this.announcement.set('');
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
