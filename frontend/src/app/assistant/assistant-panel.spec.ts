import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { httpError, query, settle, textOf } from '../../testing/dom';
import { AccountOrganization } from '../organizations/organizations.service';
import { AssistantPanel } from './assistant-panel';
import { AssistantAnswer, AssistantService, ConversationDetail, ConversationSummary } from './assistant.service';

describe('AssistantPanel', () => {
  const owner: AccountOrganization = { id: 'org-1', slug: 'demo', name: 'Demo Support', role: 'OWNER' };
  const customer: AccountOrganization = { id: 'org-2', slug: 'lumen', name: 'Lumen Clinic', role: 'CUSTOMER' };
  const answered: AssistantAnswer = {
    outcome: 'ANSWERED',
    answer: 'Invoices go out on the first business day [1]. An owner can change the contact [3].',
    sources: [
      { number: 1, available: true, documentId: 'doc-billing', documentTitle: 'Billing guide', sourceType: 'PDF', pageNumber: 2, excerpt: 'Invoices are issued monthly.' },
      { number: 3, available: true, documentId: 'doc-contact', documentTitle: 'Billing contact', sourceType: 'ARTICLE', pageNumber: null, excerpt: 'Owners edit the contact.' },
    ],
    conversationId: 'c-1',
  };
  let ask: ReturnType<typeof vi.fn>;
  let conversations: ReturnType<typeof vi.fn>;
  let conversation: ReturnType<typeof vi.fn>;
  let deleteConversation: ReturnType<typeof vi.fn>;
  let deleteConversations: ReturnType<typeof vi.fn>;
  let fixture: ComponentFixture<AssistantPanel>;

  async function render(organization: AccountOrganization) {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: AssistantService, useValue: { ask, conversations, conversation, deleteConversation, deleteConversations } },
      ],
    });
    fixture = TestBed.createComponent(AssistantPanel);
    fixture.componentRef.setInput('organization', organization);
    await settle(fixture);
  }

  const host = () => fixture.nativeElement as HTMLElement;
  const box = () => query<HTMLTextAreaElement>(fixture, '#vd-assistant-question');
  const status = () => host().querySelector('p[role="status"]')?.textContent?.trim();

  async function type(text: string) {
    box().value = text;
    box().dispatchEvent(new Event('input'));
    await settle(fixture);
  }

  async function askQuestion(text: string) {
    await type(text);
    box().dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true }));
    await settle(fixture);
  }

  beforeEach(() => {
    ask = vi.fn().mockResolvedValue(answered);
    conversations = vi.fn().mockResolvedValue([]);
    conversation = vi.fn();
    deleteConversation = vi.fn().mockResolvedValue(undefined);
    deleteConversations = vi.fn().mockResolvedValue(undefined);
  });

  it('explains what the assistant answers from, by role', async () => {
    await render(owner);
    expect(textOf(fixture)).toContain("Answers come only from Demo Support's published documents, internal ones included.");
    expect(textOf(fixture)).toContain('the assistant remembers the last 4 messages of this conversation');
    expect(textOf(fixture)).toContain("Questions go to Google Gemini's free tier, so use demo data only.");
    expect(box().placeholder).toBe('Ask a question…');
    expect(host().querySelector('#vd-assistant-new')).toBeNull();

    TestBed.resetTestingModule();
    await render(customer);
    expect(textOf(fixture)).toContain('Answers come only from the help articles Lumen Clinic shares with customers.');
  });

  it('sends with Enter in the interface language, adds a line with Shift+Enter and shows the search while waiting', async () => {
    let resolve!: (answer: AssistantAnswer) => void;
    ask.mockReturnValue(new Promise<AssistantAnswer>((done) => (resolve = done)));
    await render(owner);

    await type('When are invoices sent?');
    box().dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', shiftKey: true, bubbles: true }));
    await settle(fixture);
    expect(ask).not.toHaveBeenCalled();

    box().dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true }));
    await settle(fixture);
    expect(ask).toHaveBeenCalledWith('org-1', 'When are invoices sent?', 'en', null);
    expect(box().value).toBe('');
    expect(textOf(fixture)).toContain('You asked: When are invoices sent?');
    expect(textOf(fixture)).toContain("Searching Demo Support's knowledge…");
    expect(query<HTMLButtonElement>(fixture, '.vd-assistant-send').disabled).toBe(true);

    // Another question can't go out while one is waiting.
    await askQuestion('Another one');
    expect(ask).toHaveBeenCalledTimes(1);

    resolve(answered);
    await settle(fixture);
    expect(query<HTMLButtonElement>(fixture, '.vd-assistant-send').disabled).toBe(false);
  });

  it('shows the answer with its citations and the evidence of each source', async () => {
    await render(owner);
    await askQuestion('When are invoices sent?');

    const answer = query(fixture, '.vd-assistant-answer');
    expect(answer.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      'Invoices go out on the first business day1. An owner can change the contact3.',
    );
    const cites = [...answer.querySelectorAll<HTMLButtonElement>('.vd-cite')];
    expect(cites.map((cite) => cite.getAttribute('aria-label'))).toEqual([
      'Source 1: Billing guide, page 2',
      'Source 3: Billing contact',
    ]);
    expect(status()).toBe('Answer ready, with 2 sources.');

    const tabs = [...host().querySelectorAll<HTMLElement>('[role="tab"]')];
    const visible = (tab: HTMLElement) =>
      [...tab.children].filter((part) => !part.classList.contains('vd-visually-hidden')).map((part) => part.textContent?.trim());
    expect(tabs.map(visible)).toEqual([['1', 'p. 2'], ['3', 'Billing contact']]);
    const hidden = (tab: HTMLElement) => [...tab.querySelectorAll('.vd-visually-hidden')].map((part) => part.textContent?.trim());
    expect(tabs.map(hidden)).toEqual([['Source 1:', ', Billing guide'], ['Source 3:']]);
    expect(tabs[0].getAttribute('aria-selected')).toBe('true');
    expect(textOf(fixture)).toContain('2 passages · 2 documents');
    let panel = query(fixture, '.vd-evidence-panel:not([inert])');
    expect(panel.textContent).toContain('Invoices are issued monthly.');
    expect(panel.textContent).toContain('PDF · page 2');
    expect(panel.querySelector('a')?.getAttribute('href')).toBe('/o/org-1/knowledge/doc-billing');
    expect(panel.querySelector('a')?.textContent?.trim()).toBe('Open PDF');

    cites[1].click();
    await settle(fixture);
    expect(cites[1].hasAttribute('data-selected')).toBe(true);
    expect(tabs[1].getAttribute('aria-selected')).toBe('true');
    panel = query(fixture, '.vd-evidence-panel:not([inert])');
    expect(panel.textContent).toContain('Owners edit the contact.');
    expect(panel.querySelector('a')?.getAttribute('href')).toBe('/o/org-1/knowledge/doc-contact');
    expect(panel.querySelector('a')?.textContent?.trim()).toBe('Open article');
  });

  it('shows a list the model writes in Markdown as a list, with its citations', async () => {
    ask.mockResolvedValue({ ...answered, answer: 'Do this:\n\n* Treat it as an incident [1].\n* Call the on-call engineer [3].' });
    await render(owner);
    await askQuestion('What do I do?');

    const items = [...host().querySelectorAll('.vd-assistant-answer ul > li')];
    expect(items.map((item) => item.textContent?.replace(/\s+/g, ' ').trim())).toEqual([
      'Treat it as an incident1.',
      'Call the on-call engineer3.',
    ]);
    expect(items[0].querySelector('.vd-cite')?.getAttribute('aria-label')).toBe('Source 1: Billing guide, page 2');
  });

  it('shows the Markdown emphasis, code and headings of the model as elements, never as HTML', async () => {
    ask.mockResolvedValue({
      ...answered,
      answer: '## What to do\n\nSet **High** [1], then *call* `on-call`. <img src=x onerror=alert(1)>',
    });
    await render(owner);
    await askQuestion('What do I do?');

    const answer = host().querySelector('.vd-assistant-answer')!;
    expect(answer.querySelector('.vd-assistant-answer__heading')?.textContent).toBe('What to do');
    expect(answer.querySelector('strong')?.textContent).toBe('High');
    expect(answer.querySelector('em')?.textContent).toBe('call');
    expect(answer.querySelector('code')?.textContent).toBe('on-call');
    expect(answer.querySelector('img')).toBeNull();
    expect(answer.textContent).toContain('<img src=x onerror=alert(1)>');
  });

  it('tells a customer there is no answer and offers a request; the staff get the library only', async () => {
    ask.mockResolvedValue({ outcome: 'NO_EVIDENCE', answer: null, sources: [], conversationId: 'c-1' });
    await render(customer);
    await askQuestion('How are duplicate reminders handled?');

    expect(textOf(fixture)).toContain("No answer in Lumen Clinic's help articles");
    const links = [...host().querySelectorAll<HTMLAnchorElement>('.vd-assistant-notice a')];
    expect(links.map((link) => link.getAttribute('href'))).toEqual(['/o/org-2/tickets/new', '/o/org-2/knowledge']);
    expect(status()).toBe('No answer found in the knowledge you can read.');
    expect(host().querySelector('.vd-evidence')).toBeNull();

    TestBed.resetTestingModule();
    await render(owner);
    await askQuestion('Anything');
    expect(textOf(fixture)).toContain("No answer in Demo Support's knowledge base");
    expect([...host().querySelectorAll('.vd-assistant-notice a')].map((link) => link.getAttribute('href'))).toEqual(['/o/org-1/knowledge']);
  });

  it('says which limit was reached and when to ask again', async () => {
    const retryAt = new Date(Date.now() + 3 * 3600_000);
    ask.mockRejectedValue(new HttpErrorResponse({ status: 429, error: { status: 429, limit: 'MEMBER_DAILY', retryAt: retryAt.toISOString() } }));
    await render(owner);
    await askQuestion('When are invoices sent?');

    expect(textOf(fixture)).toContain("You've used today's questions");
    const time = new Intl.DateTimeFormat('en-US', { hour: 'numeric', minute: '2-digit' }).format(retryAt);
    expect(textOf(fixture)).toMatch(new RegExp(`again (at|tomorrow at) ${time}`.replace(/\s/g, '\\s')));
    expect(status()).toBe("You've used today's questions");
  });

  it('offers to try again when the assistant is unavailable, and asks the same question in its place', async () => {
    ask.mockRejectedValueOnce(httpError(503)).mockResolvedValueOnce(answered);
    await render(owner);
    await askQuestion('When are invoices sent?');

    expect(textOf(fixture)).toContain("The assistant isn't available right now");
    const retry = [...host().querySelectorAll<HTMLButtonElement>('.vd-assistant-notice button')].find((button) =>
      button.textContent?.includes('Try again'),
    )!;
    retry.click();
    await settle(fixture);

    // The failed turn was not saved, so the conversation is still to be started.
    expect(ask).toHaveBeenNthCalledWith(2, 'org-1', 'When are invoices sent?', 'en', null);
    expect(host().querySelector('.vd-assistant-answer')).not.toBeNull();
    // The failed attempt is replaced, so there is a single turn.
    expect(host().querySelectorAll('[data-turn]').length).toBe(1);
  });

  it('explains a role without the assistant and an organization that is no longer available', async () => {
    ask.mockRejectedValueOnce(httpError(403)).mockRejectedValueOnce(httpError(404));
    await render(owner);
    await askQuestion('First');
    expect(textOf(fixture)).toContain("Your role in Demo Support doesn't include the assistant.");
    await askQuestion('Second');
    expect(textOf(fixture)).toContain("Demo Support isn't available to your account anymore.");
  });

  it('keeps questions within 1000 characters', async () => {
    await render(owner);
    await type('x'.repeat(900));
    expect(query(fixture, '#vd-assistant-count').textContent?.trim()).toBe('900 of 1,000 characters');

    await askQuestion('x'.repeat(1001));
    expect(ask).not.toHaveBeenCalled();
    expect(box().getAttribute('aria-invalid')).toBe('true');
    expect(query(fixture, '#vd-assistant-count').textContent?.trim()).toBe('Questions can have up to 1,000 characters (1,001 now).');
    expect(box().getAttribute('aria-describedby')).toBe('vd-assistant-count vd-assistant-foot');

    await askQuestion('   ');
    expect(ask).not.toHaveBeenCalled();
  });

  it('keeps the conversation as a thread and continues it with each question', async () => {
    const greeting: AssistantAnswer = { outcome: 'CONVERSATION', answer: 'Hi! Ask me about the documents.', sources: [], conversationId: 'c-1' };
    ask.mockResolvedValueOnce(answered).mockResolvedValueOnce(greeting).mockResolvedValueOnce(answered);
    await render(owner);

    await askQuestion('When are invoices sent?');
    expect(box().placeholder).toBe('Ask another question…');
    await askQuestion('Thanks!');
    await askQuestion('Who can change the contact?');

    expect(ask).toHaveBeenNthCalledWith(1, 'org-1', 'When are invoices sent?', 'en', null);
    expect(ask).toHaveBeenNthCalledWith(2, 'org-1', 'Thanks!', 'en', 'c-1');
    expect(ask).toHaveBeenNthCalledWith(3, 'org-1', 'Who can change the contact?', 'en', 'c-1');
    const turns = [...host().querySelectorAll<HTMLElement>('[data-turn]')];
    expect(turns.map((turn) => turn.querySelector('.vd-assistant-question')?.textContent?.replace('You asked:', '').trim())).toEqual([
      'When are invoices sent?',
      'Thanks!',
      'Who can change the contact?',
    ]);
    expect(host().querySelector('.vd-assistant-memory')).toBeNull();
  });

  it('shows a reply to a greeting without evidence, saying it needs no sources', async () => {
    ask.mockResolvedValue({ outcome: 'CONVERSATION', answer: 'Hello! What would you like to know?', sources: [], conversationId: 'c-1' });
    await render(customer);
    await askQuestion('Hello');

    expect(query(fixture, '.vd-assistant-answer').textContent?.trim()).toBe('Hello! What would you like to know?');
    expect(textOf(fixture)).toContain('Conversation · no sources needed');
    expect(host().querySelector('.vd-evidence')).toBeNull();
    expect(status()).toBe('Answer ready.');
  });

  it('opens the evidence of the newest answer and folds the older ones, which a citation opens again', async () => {
    await render(owner);
    await askQuestion('When are invoices sent?');
    await askQuestion('And the contact?');

    const toggles = [...host().querySelectorAll<HTMLButtonElement>('.vd-evidence__toggle')];
    expect(toggles.map((toggle) => toggle.getAttribute('aria-expanded'))).toEqual(['false', 'true']);
    expect(toggles[0].textContent).toContain('2 passages · 2 documents');
    const [first, second] = [...host().querySelectorAll<HTMLElement>('[data-turn]')];
    expect(first.querySelector('[role="tab"]')).toBeNull();
    expect(second.querySelectorAll('[role="tab"]').length).toBe(2);

    first.querySelectorAll<HTMLButtonElement>('.vd-cite')[1].click();
    await settle(fixture);
    expect(toggles[0].getAttribute('aria-expanded')).toBe('true');
    expect(first.querySelectorAll('[role="tab"]')[1].getAttribute('aria-selected')).toBe('true');
    expect(first.querySelector('.vd-evidence-panel:not([inert])')?.textContent).toContain('Owners edit the contact.');
    expect(first.querySelectorAll('.vd-cite')[1].hasAttribute('data-selected')).toBe(true);
    // The other answer keeps its own selection.
    expect(second.querySelectorAll('[role="tab"]')[0].getAttribute('aria-selected')).toBe('true');

    toggles[1].click();
    await settle(fixture);
    expect(toggles[1].getAttribute('aria-expanded')).toBe('false');
    expect(second.querySelector('[role="tab"]')).toBeNull();
  });

  it('marks where the turns the server sends with the next question begin', async () => {
    ask.mockRejectedValueOnce(httpError(503));
    await render(owner);
    await askQuestion('Failed');
    for (const question of ['Q1', 'Q2', 'Q3', 'Q4', 'Q5']) {
      await askQuestion(question);
    }

    expect(ask.mock.calls.at(-1)).toEqual(['org-1', 'Q5', 'en', 'c-1']);
    const memory = query(fixture, '.vd-assistant-memory');
    expect(memory.textContent?.trim()).toBe("Messages above aren't sent with your next question");
    expect((memory.nextElementSibling as HTMLElement).querySelector('.vd-assistant-question')?.textContent).toContain('Q2');
  });

  it('starts a new conversation, the earlier one kept on the server, and keeps what is being written', async () => {
    await render(owner);
    await askQuestion('When are invoices sent?');
    await type('Half a question');

    query<HTMLButtonElement>(fixture, '#vd-assistant-new').click();
    await settle(fixture);
    expect(host().querySelector('[data-turn]')).toBeNull();
    expect(textOf(fixture)).toContain('Answers you can check');
    expect(box().value).toBe('Half a question');
    expect(document.activeElement).toBe(box());
    expect(status()).toBe('New conversation started.');

    await askQuestion('Hello again');
    expect(ask).toHaveBeenLastCalledWith('org-1', 'Hello again', 'en', null);
  });

  it('drops an answer that arrives after a new conversation started', async () => {
    let resolve!: (answer: AssistantAnswer) => void;
    ask.mockReturnValue(new Promise<AssistantAnswer>((done) => (resolve = done)));
    await render(owner);
    await askQuestion('When are invoices sent?');

    query<HTMLButtonElement>(fixture, '#vd-assistant-new').click();
    await settle(fixture);
    resolve(answered);
    await settle(fixture);
    expect(host().querySelector('[data-turn]')).toBeNull();
  });

  it('starts another session in another organization and drops an answer that arrives late', async () => {
    let resolve!: (answer: AssistantAnswer) => void;
    ask.mockReturnValue(new Promise<AssistantAnswer>((done) => (resolve = done)));
    await render(owner);
    await askQuestion('When are invoices sent?');

    fixture.componentRef.setInput('organization', customer);
    await settle(fixture);
    expect(textOf(fixture)).toContain('Answers come only from the help articles Lumen Clinic shares with customers.');

    resolve(answered);
    await settle(fixture);
    expect(host().querySelector('.vd-assistant-answer')).toBeNull();
    expect(textOf(fixture)).not.toContain('When are invoices sent?');
  });

  describe('saved conversations', () => {
    const now = Date.now();
    const iso = (msAgo: number) => new Date(now - msAgo).toISOString();
    const saved: ConversationSummary[] = [
      { id: 'c-1', title: 'When are invoices sent?', turnCount: 3, createdAt: iso(7_200_000), lastMessageAt: iso(300_000) },
      { id: 'c-2', title: 'Cómo cambio la contraseña', turnCount: 1, createdAt: iso(40 * 86_400_000), lastMessageAt: iso(10 * 86_400_000) },
    ];
    const detail: ConversationDetail = {
      id: 'c-2',
      title: 'Cómo cambio la contraseña',
      createdAt: iso(10 * 86_400_000),
      lastMessageAt: iso(10 * 86_400_000),
      turns: [
        {
          position: 1,
          question: 'How do I reset a password?',
          outcome: 'ANSWERED',
          answer: 'From Settings [1], or ask an owner [2].',
          createdAt: iso(10 * 86_400_000),
          sources: [
            { number: 1, available: true, documentId: 'doc-reset', documentTitle: 'Reset guide', sourceType: 'ARTICLE', pageNumber: null, excerpt: 'Open Settings, Security.' },
            { number: 2, available: false },
          ],
        },
        { position: 2, question: 'Thanks', outcome: 'CONVERSATION', answer: "You're welcome!", createdAt: iso(10 * 86_400_000), sources: [] },
      ],
    };

    async function openList() {
      query<HTMLButtonElement>(fixture, '#vd-assistant-history').click();
      await settle(fixture);
    }

    const rows = () => [...host().querySelectorAll<HTMLElement>('.vd-history-row')];

    it('lists them by day in place of the thread, with the one open now marked, and goes back with Escape', async () => {
      conversations.mockResolvedValue(saved);
      await render(owner);
      await askQuestion('When are invoices sent?');
      await openList();

      expect(conversations).toHaveBeenCalledWith('org-1');
      expect(query(fixture, '#vd-assistant-title').textContent?.trim()).toBe('Conversations');
      expect(host().querySelector('#vd-assistant-question')).toBeNull();
      expect([...host().querySelectorAll('.vd-history-group')].map((group) => group.textContent?.trim())).toEqual(['Today', 'Earlier']);
      expect(rows()[0].textContent).toContain('5 minutes ago · 3 questions');
      expect(rows()[0].textContent).toContain('Open now');
      expect(rows()[0].querySelector('[aria-current="true"]')).not.toBeNull();
      expect(rows()[1].textContent).toContain('1 question');
      expect(document.activeElement).toBe(query(fixture, '#vd-history-search'));

      const search = query<HTMLInputElement>(fixture, '#vd-history-search');
      search.value = 'contrasena';
      search.dispatchEvent(new Event('input'));
      await settle(fixture);
      expect(rows().map((row) => row.querySelector('.vd-history-title')?.textContent)).toEqual(['Cómo cambio la contraseña']);
      search.value = 'nothing like it';
      search.dispatchEvent(new Event('input'));
      await settle(fixture);
      expect(textOf(fixture)).toContain('No conversations match “nothing like it”.');

      const escape = new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true });
      search.dispatchEvent(escape);
      await settle(fixture);
      expect(search.value).toBe('');
      query(fixture, '.vd-history').dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
      await settle(fixture);
      expect(host().querySelector('.vd-history')).toBeNull();
      expect(textOf(fixture)).toContain('When are invoices sent?');
      expect(document.activeElement).toBe(query(fixture, '#vd-assistant-history'));
    });

    it('opens one where it was left, with its unavailable sources said, and continues it', async () => {
      conversations.mockResolvedValue(saved);
      conversation.mockResolvedValue(detail);
      await render(owner);
      await openList();
      rows()[1].querySelector<HTMLButtonElement>('.vd-history-open')!.click();
      await settle(fixture);

      expect(conversation).toHaveBeenCalledWith('org-1', 'c-2');
      expect(query(fixture, '.vd-assistant-resumed').textContent).toContain('From your history · last message 10 days ago');
      expect(host().querySelectorAll('[data-turn]').length).toBe(2);
      expect(status()).toBe('Opened “Cómo cambio la contraseña”.');
      expect(document.activeElement).toBe(box());
      const tabs = [...host().querySelectorAll<HTMLElement>('[role="tab"]')];
      expect(tabs[0].textContent).toContain('Reset guide');
      expect(tabs[1].textContent).toContain('Not available');
      expect(tabs[1].hasAttribute('data-unavailable')).toBe(true);
      expect(query(fixture, '.vd-evidence__toggle').textContent).toContain('2 passages · 1 document · 1 unavailable');
      host().querySelectorAll<HTMLButtonElement>('.vd-cite')[1].click();
      await settle(fixture);
      expect(query(fixture, '.vd-evidence-panel:not([inert])').textContent).toContain("This source isn't available anymore");
      expect(host().querySelectorAll<HTMLButtonElement>('.vd-cite')[1].getAttribute('aria-label')).toBe('Source 2: no longer available');

      ask.mockResolvedValue({ ...answered, conversationId: 'c-2' });
      await askQuestion('And for a customer?');
      expect(ask).toHaveBeenLastCalledWith('org-1', 'And for a customer?', 'en', 'c-2');
      expect(host().querySelector('.vd-assistant-resumed')).toBeNull();
    });

    it('deletes one after a confirmation, focusing Cancel first, and all of them', async () => {
      conversations.mockResolvedValue(saved);
      await render(owner);
      await askQuestion('When are invoices sent?');
      await openList();

      rows()[0].querySelector<HTMLButtonElement>('.vd-history-delete')!.click();
      await settle(fixture);
      expect(textOf(fixture)).toContain('Delete “When are invoices sent?”? This can\'t be undone.');
      expect(document.activeElement).toBe(query(fixture, '#vd-history-cancel'));
      query<HTMLButtonElement>(fixture, '#vd-history-cancel').click();
      await settle(fixture);
      expect(deleteConversation).not.toHaveBeenCalled();
      expect(document.activeElement).toBe(query(fixture, '[data-delete="c-1"]'));

      query<HTMLButtonElement>(fixture, '[data-delete="c-1"]').click();
      await settle(fixture);
      [...host().querySelectorAll<HTMLButtonElement>('.vd-history-confirm button')].find((button) => button.textContent?.trim() === 'Delete')!.click();
      await settle(fixture);
      expect(deleteConversation).toHaveBeenCalledWith('org-1', 'c-1');
      expect(rows().length).toBe(1);
      expect(status()).toBe('Conversation deleted.');
      expect(document.activeElement).toBe(query(fixture, '[data-open="c-2"]'));

      query<HTMLButtonElement>(fixture, '#vd-history-delete-all').click();
      await settle(fixture);
      expect(textOf(fixture)).toContain("Delete your only conversation? This can't be undone.");
      [...host().querySelectorAll<HTMLButtonElement>('.vd-history-confirm button')].find((button) => button.textContent?.trim() === 'Delete all')!.click();
      await settle(fixture);
      expect(deleteConversations).toHaveBeenCalledWith('org-1');
      expect(textOf(fixture)).toContain('No saved conversations yet');
      expect(status()).toBe('All conversations deleted.');
      expect(document.activeElement).toBe(query(fixture, '#vd-history-start'));

      // The deleted conversation was open: the next question starts another one.
      query<HTMLButtonElement>(fixture, '#vd-history-start').click();
      await settle(fixture);
      expect(host().querySelector('[data-turn]')).toBeNull();
      await askQuestion('Fresh start');
      expect(ask).toHaveBeenLastCalledWith('org-1', 'Fresh start', 'en', null);
    });

    it('says when the list fails to load and loads it again', async () => {
      conversations.mockRejectedValueOnce(httpError(503)).mockResolvedValueOnce(saved);
      await render(customer);
      await openList();
      expect(textOf(fixture)).toContain("We couldn't load your conversations");

      [...host().querySelectorAll<HTMLButtonElement>('.vd-assistant-notice button')].find((button) => button.textContent?.includes('Try again'))!.click();
      await settle(fixture);
      expect(rows().length).toBe(2);
    });

    it('proposes a new conversation when the open one is full or no longer available', async () => {
      await render(owner);
      await askQuestion('When are invoices sent?');
      ask.mockRejectedValueOnce(httpError(409)).mockRejectedValueOnce(httpError(404));
      await askQuestion('One more');
      expect(textOf(fixture)).toContain('This conversation is full');
      expect(status()).toBe('This conversation is full.');
      await askQuestion('And another');
      expect(textOf(fixture)).toContain("This conversation isn't available anymore");
      expect(textOf(fixture)).not.toContain("Demo Support isn't available to your account anymore.");

      const start = [...host().querySelectorAll<HTMLButtonElement>('.vd-assistant-notice button')].find((button) => button.textContent?.includes('New conversation'))!;
      start.click();
      await settle(fixture);
      ask.mockResolvedValue(answered);
      await askQuestion('Again');
      expect(ask).toHaveBeenLastCalledWith('org-1', 'Again', 'en', null);
    });
  });
});
