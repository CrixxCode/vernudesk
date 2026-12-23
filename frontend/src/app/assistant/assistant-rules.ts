import { AnswerSource, AssistantLimit } from './assistant.service';

/** A piece of an answer's text: plain text, or a citation of the source with that number. */
export type AnswerPart = { kind: 'text'; text: string } | { kind: 'cite'; number: number };

/** A block of the answer: a paragraph, or a list whose items are made of parts too. */
export type AnswerBlock =
  | { kind: 'paragraph'; parts: AnswerPart[] }
  | { kind: 'list'; ordered: boolean; items: AnswerPart[][] };

const CITATION = /[ \t]*\[(\d{1,3})]/g;
/** Bold and italic markers the model may add; the panel shows plain text. */
const EMPHASIS = /\*\*|__/g;
/** A list item as the model writes it in Markdown: "* ", "- ", "• " or "1. ". */
const ITEM = /^[ \t]*(?:([*\-•])|(\d{1,2})[.)])[ \t]+(.*)$/;

/**
 * The answer as paragraphs and lists of text and citations. The model often answers in Markdown
 * lists, so lines that start like a list item become one; any other Markdown is shown as text,
 * never as HTML. The server already removed citations of excerpts it did not send (VD-S4-06); one
 * without a source here is dropped all the same, so a citation never points to nothing. Single
 * line breaks stay inside a paragraph.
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
  for (const line of answer.replace(EMPHASIS, '').split('\n')) {
    const item = ITEM.exec(line);
    if (item) {
      closeParagraph();
      const ordered = item[2] !== undefined;
      const parts = partsOf(item[3].trim(), numbers);
      const last = blocks.at(-1);
      if (last?.kind === 'list' && last.ordered === ordered) {
        last.items.push(parts);
      } else {
        blocks.push({ kind: 'list', ordered, items: [parts] });
      }
    } else if (line.trim() === '') {
      closeParagraph();
    } else {
      paragraph.push(line);
    }
  }
  closeParagraph();
  return blocks;
}

function partsOf(text: string, numbers: ReadonlySet<number>): AnswerPart[] {
  const parts: AnswerPart[] = [];
  let last = 0;
  for (const match of text.matchAll(CITATION)) {
    pushText(parts, text.slice(last, match.index));
    const number = Number(match[1]);
    if (numbers.has(number)) {
      parts.push({ kind: 'cite', number });
    }
    last = match.index + match[0].length;
  }
  pushText(parts, text.slice(last));
  return parts;
}

function pushText(parts: AnswerPart[], text: string): void {
  if (text) {
    parts.push({ kind: 'text', text });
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
  if (source.sourceType === 'PDF' && source.pageNumber !== null) {
    return $localize`:Short label of a PDF page in a tab:p. ${source.pageNumber}:page:`;
  }
  const sameDocument = sources.filter((other) => other.documentId === source.documentId);
  if (sameDocument.length < 2) {
    return source.documentTitle;
  }
  return $localize`Passage ${sameDocument.indexOf(source) + 1}:position:`;
}

/** Where the passage is: "PDF · page 4" or "Article". */
export function sourceLocation(source: AnswerSource): string {
  if (source.sourceType === 'PDF') {
    return source.pageNumber === null ? $localize`PDF` : $localize`PDF · page ${source.pageNumber}:page:`;
  }
  return $localize`Article`;
}

/** The accessible name of a source's tab and of the citations that select it. */
export function sourceName(source: AnswerSource): string {
  return source.sourceType === 'PDF' && source.pageNumber !== null
    ? $localize`Source ${source.number}:number:: ${source.documentTitle}:title:, page ${source.pageNumber}:page:`
    : $localize`Source ${source.number}:number:: ${source.documentTitle}:title:`;
}

/** "2 passages · 1 document". */
export function evidenceSummary(sources: readonly AnswerSource[]): string {
  const passages = sources.length;
  const documents = new Set(sources.map((source) => source.documentId)).size;
  const passagesText = passages === 1 ? $localize`1 passage` : $localize`${passages}:count: passages`;
  const documentsText = documents === 1 ? $localize`1 document` : $localize`${documents}:count: documents`;
  return `${passagesText} · ${documentsText}`;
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
