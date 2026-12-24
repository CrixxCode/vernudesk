import { AnswerSource, AssistantLimit } from './assistant.service';

/** How a piece of text is shown: the Markdown emphasis and code the model wrote, never HTML. */
export type TextStyle = 'strong' | 'em' | 'strong-em' | 'code';

/** A piece of an answer's text: text, plain or styled, or a citation of the source with that number. */
export type AnswerPart = { kind: 'text'; text: string; style?: TextStyle } | { kind: 'cite'; number: number };

/** A block of the answer: a paragraph, a heading, or a list whose items are made of parts too. */
export type AnswerBlock =
  | { kind: 'paragraph'; parts: AnswerPart[] }
  | { kind: 'heading'; parts: AnswerPart[] }
  | { kind: 'list'; ordered: boolean; items: AnswerPart[][] };

const CITATION = /[ \t]*\[(\d{1,3})]/g;
/** A list item as the model writes it in Markdown: "* ", "- ", "• " or "1. ", indented or not. */
const ITEM = /^[ \t]*(?:([*\-•+])|(\d{1,2})[.)])[ \t]+(.*)$/;
/** A Markdown heading, "## Steps"; its closing hashes are dropped. */
const HEADING = /^[ \t]*#{1,6}[ \t]+(.*?)[ \t#]*$/;
/** A thematic break, "---" or "* * *": it only separates blocks. */
const RULE = /^[ \t]*([*\-_])(?:[ \t]*\1){2,}[ \t]*$/;
/** A quoted line, "> text": the quote marker is dropped. */
const QUOTE = /^[ \t]*>[ \t]?/;
/** A Markdown link, "[text](https://…)": shown as text, never as a link (an excerpt could carry phishing). */
const LINK = /\[([^\]\n]+)]\(([^)\s]+)\)/g;
/** Emphasis markers left without a pair. */
const STRAY_EMPHASIS = /\*\*|__/g;

/** Inline Markdown, in order of precedence when two start at the same place. */
const INLINE: readonly { pattern: RegExp; code?: true; strong?: true; em?: true }[] = [
  { pattern: /`([^`\n]+)`/, code: true },
  { pattern: /\*\*(?=\S)([\s\S]+?)(?<=\S)\*\*/, strong: true },
  { pattern: /__(?=\S)([\s\S]+?)(?<=\S)__/, strong: true },
  { pattern: /\*(?=[^\s*])([\s\S]+?)(?<=[^\s*])\*/, em: true },
  { pattern: /(?<![\p{L}\p{N}_])_(?=[^\s_])([\s\S]+?)(?<=[^\s_])_(?![\p{L}\p{N}_])/u, em: true },
];

/**
 * The answer as paragraphs, headings and lists of text and citations. The model answers in
 * Markdown, so a safe subset is kept: lists, headings, bold, italics and inline code. Quote markers
 * and thematic breaks are dropped, links are shown as their text and address, and anything else is
 * shown as text, never as HTML. The server already removed citations of excerpts it did not send
 * (VD-S4-06); one without a source here is dropped all the same, so a citation never points to
 * nothing. Single line breaks stay inside a paragraph.
 */
export function answerBlocks(answer: string, numbers: ReadonlySet<number>): AnswerBlock[] {
  const blocks: AnswerBlock[] = [];
  let paragraph: string[] = [];
  const closeParagraph = () => {
    const parts = partsOf(paragraph.join('\n').trim(), numbers);
    if (parts.length > 0) {
      blocks.push({ kind: 'paragraph', parts });
    }
    paragraph = [];
  };
  for (const raw of answer.split('\n')) {
    const line = raw.replace(QUOTE, '');
    const heading = HEADING.exec(line);
    const item = RULE.test(line) ? null : ITEM.exec(line);
    if (RULE.test(line) || line.trim() === '') {
      closeParagraph();
    } else if (heading) {
      closeParagraph();
      const parts = partsOf(heading[1].trim(), numbers);
      if (parts.length > 0) {
        blocks.push({ kind: 'heading', parts });
      }
    } else if (item) {
      closeParagraph();
      const ordered = item[2] !== undefined;
      const parts = partsOf(item[3].trim(), numbers);
      const last = blocks.at(-1);
      if (last?.kind === 'list' && last.ordered === ordered) {
        last.items.push(parts);
      } else {
        blocks.push({ kind: 'list', ordered, items: [parts] });
      }
    } else {
      paragraph.push(line);
    }
  }
  closeParagraph();
  return blocks;
}

function partsOf(text: string, numbers: ReadonlySet<number>): AnswerPart[] {
  const parts: AnswerPart[] = [];
  const linked = text.replace(LINK, (_, label: string, url: string) => (label === url ? url : `${label} (${url})`));
  inline(linked, false, false, numbers, parts);
  return parts;
}

/** Splits the text at the first inline Markdown, styles what it wraps, and goes on with the rest. */
function inline(text: string, strong: boolean, em: boolean, numbers: ReadonlySet<number>, parts: AnswerPart[]): void {
  let first: { rule: (typeof INLINE)[number]; match: RegExpExecArray } | null = null;
  for (const rule of INLINE) {
    const match = rule.pattern.exec(text);
    if (match && (first === null || match.index < first.match.index)) {
      first = { rule, match };
    }
  }
  if (first === null) {
    citations(text.replace(STRAY_EMPHASIS, ''), styleOf(strong, em), numbers, parts);
    return;
  }
  const { rule, match } = first;
  inline(text.slice(0, match.index), strong, em, numbers, parts);
  if (rule.code) {
    pushText(parts, match[1], 'code');
  } else {
    inline(match[1], strong || !!rule.strong, em || !!rule.em, numbers, parts);
  }
  inline(text.slice(match.index + match[0].length), strong, em, numbers, parts);
}

function citations(text: string, style: TextStyle | undefined, numbers: ReadonlySet<number>, parts: AnswerPart[]): void {
  let last = 0;
  for (const match of text.matchAll(CITATION)) {
    pushText(parts, text.slice(last, match.index), style);
    const number = Number(match[1]);
    if (numbers.has(number)) {
      parts.push({ kind: 'cite', number });
    }
    last = match.index + match[0].length;
  }
  pushText(parts, text.slice(last), style);
}

function styleOf(strong: boolean, em: boolean): TextStyle | undefined {
  if (strong && em) {
    return 'strong-em';
  }
  return strong ? 'strong' : em ? 'em' : undefined;
}

/** Adds text, joined to the previous piece when it has the same style. */
function pushText(parts: AnswerPart[], text: string, style?: TextStyle): void {
  if (!text) {
    return;
  }
  const previous = parts.at(-1);
  if (previous?.kind === 'text' && previous.style === style) {
    previous.text += text;
  } else {
    parts.push(style ? { kind: 'text', text, style } : { kind: 'text', text });
  }
}

/** The length the server checks: characters (not UTF-16 units) once trimmed. */
export function questionLength(question: string): number {
  return [...question.trim()].length;
}

/**
 * The label of a source's tab. The number comes before it in its own badge, and the document's
 * title is shown inside the passage, so the tab only tells passages apart: the page of a PDF, the
 * title of an article cited once, or "Passage 2" for the second passage of the same article.
 */
export function tabLabel(source: AnswerSource, sources: readonly AnswerSource[]): string {
  if (!source.available) {
    return $localize`:Tab of a saved answer's source that can't be read now:Not available`;
  }
  if (source.sourceType === 'PDF' && source.pageNumber !== null) {
    return $localize`:Short label of a PDF page in a tab:p. ${source.pageNumber}:page:`;
  }
  const sameDocument = sources.filter((other) => other.available && other.documentId === source.documentId);
  if (sameDocument.length < 2) {
    return source.documentTitle;
  }
  return $localize`Passage ${sameDocument.indexOf(source) + 1}:position:`;
}

/** Where the passage is: "PDF · page 4" or "Article". */
export function sourceLocation(source: AnswerSource): string {
  if (!source.available) {
    return '';
  }
  if (source.sourceType === 'PDF') {
    return source.pageNumber === null ? $localize`PDF` : $localize`PDF · page ${source.pageNumber}:page:`;
  }
  return $localize`Article`;
}

/** The accessible name of a source's tab and of the citations that select it. */
export function sourceName(source: AnswerSource): string {
  if (!source.available) {
    return $localize`Source ${source.number}:number:: no longer available`;
  }
  return source.sourceType === 'PDF' && source.pageNumber !== null
    ? $localize`Source ${source.number}:number:: ${source.documentTitle}:title:, page ${source.pageNumber}:page:`
    : $localize`Source ${source.number}:number:: ${source.documentTitle}:title:`;
}

/** "2 passages · 1 document", and in a saved answer "· 1 unavailable". */
export function evidenceSummary(sources: readonly AnswerSource[]): string {
  const passages = sources.length;
  const available = sources.filter((source) => source.available);
  const documents = new Set(available.map((source) => source.documentId)).size;
  const unavailable = passages - available.length;
  const passagesText = passages === 1 ? $localize`1 passage` : $localize`${passages}:count: passages`;
  const parts = [passagesText];
  if (documents > 0) {
    parts.push(documents === 1 ? $localize`1 document` : $localize`${documents}:count: documents`);
  }
  if (unavailable > 0) {
    parts.push($localize`:Count of a saved answer's sources that can't be read now:${unavailable}:count: unavailable`);
  }
  return parts.join(' · ');
}

/** The groups of the conversation list, by the day of the last message in the reader's time zone. */
export type HistoryGroup = 'today' | 'yesterday' | 'week' | 'earlier';

export function historyGroup(at: Date, now: Date): HistoryGroup {
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  const day = new Date(at.getFullYear(), at.getMonth(), at.getDate());
  const days = Math.round((today.getTime() - day.getTime()) / 86_400_000);
  if (days <= 0) {
    return 'today';
  }
  if (days === 1) {
    return 'yesterday';
  }
  return days <= 7 ? 'week' : 'earlier';
}

export function historyGroupLabel(group: HistoryGroup): string {
  switch (group) {
    case 'today':
      return $localize`:Group of the conversation list:Today`;
    case 'yesterday':
      return $localize`:Group of the conversation list:Yesterday`;
    case 'week':
      return $localize`:Group of the conversation list:Previous 7 days`;
    default:
      return $localize`:Group of the conversation list:Earlier`;
  }
}

/** The conversations in their groups, keeping their order (the latest first). */
export function groupConversations<T extends { lastMessageAt: string }>(
  conversations: readonly T[],
  now: Date,
): { group: HistoryGroup; conversations: T[] }[] {
  const groups: { group: HistoryGroup; conversations: T[] }[] = [];
  for (const conversation of conversations) {
    const group = historyGroup(new Date(conversation.lastMessageAt), now);
    const last = groups.at(-1);
    if (last?.group === group) {
      last.conversations.push(conversation);
    } else {
      groups.push({ group, conversations: [conversation] });
    }
  }
  return groups;
}

/** The conversations whose title holds the query, case and accents ignored. */
export function filterConversations<T extends { title: string }>(conversations: readonly T[], query: string): T[] {
  const words = fold(query).split(/\s+/).filter(Boolean);
  if (words.length === 0) {
    return [...conversations];
  }
  return conversations.filter((conversation) => {
    const title = fold(conversation.title);
    return words.every((word) => title.includes(word));
  });
}

function fold(text: string): string {
  return text.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase().trim();
}

/** How long ago, in the reader's language: "now", "5 minutes ago", "yesterday", "3 days ago". */
export function relativeTime(at: Date, now: Date, locale: string): string {
  const format = new Intl.RelativeTimeFormat(locale, { numeric: 'auto' });
  const seconds = Math.round((at.getTime() - now.getTime()) / 1000);
  if (seconds > -60) {
    return format.format(0, 'second');
  }
  const minutes = Math.round(seconds / 60);
  if (minutes > -60) {
    return format.format(minutes, 'minute');
  }
  const group = historyGroup(at, now);
  if (group === 'today') {
    return format.format(Math.round(minutes / 60), 'hour');
  }
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  const day = new Date(at.getFullYear(), at.getMonth(), at.getDate());
  return format.format(-Math.round((today.getTime() - day.getTime()) / 86_400_000), 'day');
}

/** "1 question" or "12 questions": the turns of a conversation. */
export function questionsLabel(count: number): string {
  return count === 1 ? $localize`1 question` : $localize`${count}:count: questions`;
}

/**
 * When a limited person can ask again, in their own time zone: "in a minute", "at 3:00 AM",
 * "tomorrow at 12:00 AM" or, further away, the date.
 */
export function retryWhen(retryAt: Date, now: Date, locale: string): string {
  if (retryAt.getTime() - now.getTime() <= 90_000) {
    return $localize`:When the assistant can be asked again:in a minute`;
  }
  const time = new Intl.DateTimeFormat(locale, { hour: 'numeric', minute: '2-digit' }).format(retryAt);
  const tomorrow = new Date(now.getFullYear(), now.getMonth(), now.getDate() + 1);
  if (sameDay(retryAt, now)) {
    return $localize`:When the assistant can be asked again:at ${time}:time:`;
  }
  if (sameDay(retryAt, tomorrow)) {
    return $localize`:When the assistant can be asked again:tomorrow at ${time}:time:`;
  }
  const date = new Intl.DateTimeFormat(locale, { month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' }).format(retryAt);
  return $localize`:When the assistant can be asked again:on ${date}:date:`;
}

function sameDay(a: Date, b: Date): boolean {
  return a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate();
}

export interface LimitMessage {
  title: string;
  body: string;
}

/**
 * What a 429 means for the person, by the limit it reached. `when` comes from {@link retryWhen};
 * without it (an answer without `retryAt`) the message says "later".
 */
export function limitMessage(limit: AssistantLimit | null, organizationName: string, when: string | null): LimitMessage {
  const message = limitText(limit, organizationName, when ?? $localize`:When the assistant can be asked again:later`);
  // A time that ends in a period ("12:00 a. m.") must not get a second one.
  return { ...message, body: message.body.replace(/\.\.$/, '.') };
}

function limitText(limit: AssistantLimit | null, organizationName: string, later: string): LimitMessage {
  switch (limit) {
    case 'MEMBER_DAILY':
      return { title: $localize`You've used today's questions`, body: $localize`You can ask the assistant again ${later}:when:.` };
    case 'ORGANIZATION_DAILY':
      return {
        title: $localize`${organizationName}:organization: has used today's questions`,
        body: $localize`Everyone in it can ask the assistant again ${later}:when:.`,
      };
    case 'GLOBAL_MINUTE':
      return {
        title: $localize`The assistant is busy`,
        body: $localize`It's answering too many questions at once. Ask again ${later}:when:.`,
      };
    case 'GLOBAL_DAILY':
      return {
        title: $localize`The assistant has reached today's limit`,
        body: $localize`It runs on a free tier shared by every organization of this demo. Ask again ${later}:when:.`,
      };
    default:
      return { title: $localize`The assistant has reached its limit`, body: $localize`Ask again ${later}:when:.` };
  }
}

const LIMITS: readonly AssistantLimit[] = ['MEMBER_DAILY', 'ORGANIZATION_DAILY', 'GLOBAL_MINUTE', 'GLOBAL_DAILY'];

export function isAssistantLimit(value: unknown): value is AssistantLimit {
  return LIMITS.includes(value as AssistantLimit);
}
