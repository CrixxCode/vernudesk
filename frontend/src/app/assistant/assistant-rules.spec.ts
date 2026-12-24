import {
  answerBlocks,
  evidenceSummary,
  filterConversations,
  groupConversations,
  historyGroup,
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
import { AnswerSource, AvailableSource } from './assistant.service';

function source(number: number, documentId: string, title: string, pageNumber: number | null = null): AvailableSource {
  return {
    number,
    available: true,
    documentId,
    documentTitle: title,
    sourceType: pageNumber === null ? 'ARTICLE' : 'PDF',
    pageNumber,
    excerpt: `Excerpt ${number}`,
  };
}

describe('assistant rules', () => {
  describe('answerBlocks', () => {
    it('splits paragraphs and turns citations into parts, without the space before them', () => {
      expect(answerBlocks('Invoices go out monthly [1].\n\nOwners change the contact [2][3].', new Set([1, 2, 3]))).toEqual([
        {
          kind: 'paragraph',
          parts: [
            { kind: 'text', text: 'Invoices go out monthly' },
            { kind: 'cite', number: 1 },
            { kind: 'text', text: '.' },
          ],
        },
        {
          kind: 'paragraph',
          parts: [
            { kind: 'text', text: 'Owners change the contact' },
            { kind: 'cite', number: 2 },
            { kind: 'cite', number: 3 },
            { kind: 'text', text: '.' },
          ],
        },
      ]);
    });

    it('drops citations without a source and keeps single line breaks', () => {
      expect(answerBlocks('**Do this** [1] [7]\nthen that [2].', new Set([1, 2]))).toEqual([
        {
          kind: 'paragraph',
          parts: [
            { kind: 'text', text: 'Do this', style: 'strong' },
            { kind: 'cite', number: 1 },
            { kind: 'text', text: '\nthen that' },
            { kind: 'cite', number: 2 },
            { kind: 'text', text: '.' },
          ],
        },
      ]);
    });

    it('turns Markdown list items into lists, as Gemini writes them', () => {
      const blocks = answerBlocks('Follow these steps:\n\n* Treat it as an incident [1].\n- Call the on-call engineer [1].\n\n1. First [2]\n2) Second\nAfter the list.', new Set([1, 2]));
      expect(blocks).toEqual([
        { kind: 'paragraph', parts: [{ kind: 'text', text: 'Follow these steps:' }] },
        {
          kind: 'list',
          ordered: false,
          items: [
            [{ kind: 'text', text: 'Treat it as an incident' }, { kind: 'cite', number: 1 }, { kind: 'text', text: '.' }],
            [{ kind: 'text', text: 'Call the on-call engineer' }, { kind: 'cite', number: 1 }, { kind: 'text', text: '.' }],
          ],
        },
        {
          kind: 'list',
          ordered: true,
          items: [[{ kind: 'text', text: 'First' }, { kind: 'cite', number: 2 }], [{ kind: 'text', text: 'Second' }]],
        },
        { kind: 'paragraph', parts: [{ kind: 'text', text: 'After the list.' }] },
      ]);
    });

    it('keeps bold, italics and code, with citations inside, and drops markers without a pair', () => {
      expect(answerBlocks('Set **High priority [1]** and *call* the `on-call` engineer, __now__ ** _really_ [2].', new Set([1, 2]))).toEqual([
        {
          kind: 'paragraph',
          parts: [
            { kind: 'text', text: 'Set ' },
            { kind: 'text', text: 'High priority', style: 'strong' },
            { kind: 'cite', number: 1 },
            { kind: 'text', text: ' and ' },
            { kind: 'text', text: 'call', style: 'em' },
            { kind: 'text', text: ' the ' },
            { kind: 'text', text: 'on-call', style: 'code' },
            { kind: 'text', text: ' engineer, ' },
            { kind: 'text', text: 'now', style: 'strong' },
            { kind: 'text', text: '  ' },
            { kind: 'text', text: 'really', style: 'em' },
            { kind: 'cite', number: 2 },
            { kind: 'text', text: '.' },
          ],
        },
      ]);
    });

    it('does not take a multiplication, a snake_case name or a citation in code for Markdown', () => {
      expect(answerBlocks('2 * 3 * 4 is 24; set max_retry_count in `retries [1]`.', new Set([1]))).toEqual([
        {
          kind: 'paragraph',
          parts: [
            { kind: 'text', text: '2 * 3 * 4 is 24; set max_retry_count in ' },
            { kind: 'text', text: 'retries [1]', style: 'code' },
            { kind: 'text', text: '.' },
          ],
        },
      ]);
    });

    it('turns headings into lead-ins, drops rules and quote markers, and shows links as text', () => {
      const blocks = answerBlocks(
        '## Steps **now**\n> Quoted [1].\n\n---\n* Read [the guide](https://example.test/guide) or https://example.test\n  - nested item',
        new Set([1]),
      );
      expect(blocks).toEqual([
        { kind: 'heading', parts: [{ kind: 'text', text: 'Steps ' }, { kind: 'text', text: 'now', style: 'strong' }] },
        { kind: 'paragraph', parts: [{ kind: 'text', text: 'Quoted' }, { kind: 'cite', number: 1 }, { kind: 'text', text: '.' }] },
        {
          kind: 'list',
          ordered: false,
          items: [
            [{ kind: 'text', text: 'Read the guide (https://example.test/guide) or https://example.test' }],
            [{ kind: 'text', text: 'nested item' }],
          ],
        },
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

  it('says in the tab, the name and the summary when a saved source is no longer available', () => {
    const gone: AnswerSource = { number: 2, available: false };
    const sources: AnswerSource[] = [source(1, 'b', 'Billing guide'), gone, source(3, 'b', 'Billing guide')];
    expect(tabLabel(gone, sources)).toBe('Not available');
    expect(tabLabel(sources[0], sources)).toBe('Passage 1');
    expect(sourceName(gone)).toBe('Source 2: no longer available');
    expect(sourceLocation(gone)).toBe('');
    expect(evidenceSummary(sources)).toBe('3 passages · 1 document · 1 unavailable');
    expect(evidenceSummary([gone])).toBe('1 passage · 1 unavailable');
  });

  it('groups conversations by the day of their last message, in the reader\'s time zone', () => {
    const now = new Date(2026, 11, 24, 9, 30);
    expect(historyGroup(new Date(2026, 11, 24, 0, 5), now)).toBe('today');
    expect(historyGroup(new Date(2026, 11, 23, 23, 59), now)).toBe('yesterday');
    expect(historyGroup(new Date(2026, 11, 17, 12, 0), now)).toBe('week');
    expect(historyGroup(new Date(2026, 11, 16, 12, 0), now)).toBe('earlier');
    const at = (day: number) => ({ title: `Day ${day}`, lastMessageAt: new Date(2026, 11, day, 8).toISOString() });
    expect(groupConversations([at(24), at(24), at(23), at(20), at(2)], now).map((group) => [group.group, group.conversations.length])).toEqual([
      ['today', 2],
      ['yesterday', 1],
      ['week', 1],
      ['earlier', 1],
    ]);
  });

  it('finds conversations by every word of the title, ignoring case and accents', () => {
    const list = [{ title: 'Reembolso de una factura' }, { title: 'Cómo cambio mi contraseña' }, { title: 'Refunds' }];
    expect(filterConversations(list, '  ')).toEqual(list);
    expect(filterConversations(list, 'como CONTRASENA')).toEqual([list[1]]);
    expect(filterConversations(list, 'factura reembolso')).toEqual([list[0]]);
    expect(filterConversations(list, 'refund invoice')).toEqual([]);
  });

  it('says how long ago in the reader\'s language, and counts questions', () => {
    const now = new Date(2026, 11, 24, 9, 30);
    expect(relativeTime(new Date(2026, 11, 24, 9, 29, 40), now, 'en')).toBe('now');
    expect(relativeTime(new Date(2026, 11, 24, 9, 25), now, 'en')).toBe('5 minutes ago');
    expect(relativeTime(new Date(2026, 11, 24, 7, 25), now, 'en')).toBe('2 hours ago');
    expect(relativeTime(new Date(2026, 11, 23, 23, 0), now, 'en')).toBe('yesterday');
    expect(relativeTime(new Date(2026, 11, 20, 23, 0), now, 'es')).toBe('hace 4 días');
    expect(questionsLabel(1)).toBe('1 question');
    expect(questionsLabel(12)).toBe('12 questions');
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
