import {
  answerParagraphs,
  evidenceSummary,
  isAssistantLimit,
  limitMessage,
  questionLength,
  retryWhen,
  sourceLocation,
  sourceName,
  tabLabel,
} from './assistant-rules';
import { AnswerSource } from './assistant.service';

function source(number: number, documentId: string, title: string, pageNumber: number | null = null): AnswerSource {
  return {
    number,
    documentId,
    documentTitle: title,
    sourceType: pageNumber === null ? 'ARTICLE' : 'PDF',
    pageNumber,
    excerpt: `Excerpt ${number}`,
  };
}

describe('assistant rules', () => {
  describe('answerParagraphs', () => {
    it('splits paragraphs and turns citations into parts, without the space before them', () => {
      expect(answerParagraphs('Invoices go out monthly [1].\n\nOwners change the contact [2][3].', new Set([1, 2, 3]))).toEqual([
        [
          { kind: 'text', text: 'Invoices go out monthly' },
          { kind: 'cite', number: 1 },
          { kind: 'text', text: '.' },
        ],
        [
          { kind: 'text', text: 'Owners change the contact' },
          { kind: 'cite', number: 2 },
          { kind: 'cite', number: 3 },
          { kind: 'text', text: '.' },
        ],
      ]);
    });

    it('drops citations without a source and the emphasis markers, and keeps single line breaks', () => {
      expect(answerParagraphs('**Do this** [1] [7]\nthen that [2].', new Set([1, 2]))).toEqual([
        [
          { kind: 'text', text: 'Do this' },
          { kind: 'cite', number: 1 },
          { kind: 'text', text: '\nthen that' },
          { kind: 'cite', number: 2 },
          { kind: 'text', text: '.' },
        ],
      ]);
    });
  });

  it('counts characters as the server does: trimmed, by code point', () => {
    expect(questionLength('  hola  ')).toBe(4);
    expect(questionLength('😀😀')).toBe(2);
  });

  it('labels tabs by page, by title, or by passage when one article is cited twice', () => {
    const pdf = source(1, 'billing', 'Billing guide', 4);
    const article = source(2, 'reset', 'Reset your password');
    const first = source(3, 'refunds', 'Refund policy');
    const second = source(5, 'refunds', 'Refund policy');
    const sources = [pdf, article, first, second];

    expect(tabLabel(pdf, sources)).toBe('p. 4');
    expect(tabLabel(article, sources)).toBe('Reset your password');
    expect(tabLabel(first, sources)).toBe('Passage 1');
    expect(tabLabel(second, sources)).toBe('Passage 2');
  });

  it('describes where a passage is and names its source', () => {
    expect(sourceLocation(source(1, 'b', 'Billing guide', 4))).toBe('PDF · page 4');
    expect(sourceLocation(source(2, 'r', 'Reset'))).toBe('Article');
    expect(sourceName(source(1, 'b', 'Billing guide', 4))).toBe('Source 1: Billing guide, page 4');
    expect(sourceName(source(2, 'r', 'Reset'))).toBe('Source 2: Reset');
    expect(evidenceSummary([source(1, 'b', 'B', 2), source(2, 'b', 'B', 4)])).toBe('2 passages · 1 document');
    expect(evidenceSummary([source(1, 'b', 'B')])).toBe('1 passage · 1 document');
  });

  it('says when a limited person can ask again, in their time zone', () => {
    const now = new Date(2026, 11, 23, 15, 0);
    expect(retryWhen(new Date(2026, 11, 23, 15, 1), now, 'en-US')).toBe('in a minute');
    expect(retryWhen(new Date(2026, 11, 23, 21, 0), now, 'en-US')).toBe('at 9:00 PM');
    expect(retryWhen(new Date(2026, 11, 24, 0, 0), now, 'en-US')).toBe('tomorrow at 12:00 AM');
    expect(retryWhen(new Date(2026, 11, 26, 8, 30), now, 'en-US')).toBe('on Dec 26, 8:30 AM');
  });

  it('explains each limit, and says "later" without a time', () => {
    expect(limitMessage('MEMBER_DAILY', 'Demo', 'at 9:00 PM')).toEqual({
      title: "You've used today's questions",
      body: 'You can ask the assistant again at 9:00 PM.',
    });
    expect(limitMessage('ORGANIZATION_DAILY', 'Demo', null).title).toBe("Demo has used today's questions");
    expect(limitMessage('ORGANIZATION_DAILY', 'Demo', null).body).toBe('Everyone in it can ask the assistant again later.');
    expect(limitMessage('GLOBAL_MINUTE', 'Demo', 'in a minute').title).toBe('The assistant is busy');
    expect(limitMessage('GLOBAL_DAILY', 'Demo', null).body).toContain('free tier');
    expect(limitMessage(null, 'Demo', null)).toEqual({ title: 'The assistant has reached its limit', body: 'Ask again later.' });
    expect(limitMessage('MEMBER_DAILY', 'Demo', 'tomorrow at 12:00 a. m.').body).toBe('You can ask the assistant again tomorrow at 12:00 a. m.');
    expect(isAssistantLimit('GLOBAL_DAILY')).toBe(true);
    expect(isAssistantLimit('SOMETHING')).toBe(false);
  });
});
