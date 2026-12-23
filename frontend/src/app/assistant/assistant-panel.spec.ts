import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { httpError, query, settle, textOf } from '../../testing/dom';
import { AccountOrganization } from '../organizations/organizations.service';
import { AssistantPanel } from './assistant-panel';
import { AssistantAnswer, AssistantService } from './assistant.service';

describe('AssistantPanel', () => {
  const owner: AccountOrganization = { id: 'org-1', slug: 'demo', name: 'Demo Support', role: 'OWNER' };
  const customer: AccountOrganization = { id: 'org-2', slug: 'lumen', name: 'Lumen Clinic', role: 'CUSTOMER' };
  const answered: AssistantAnswer = {
    outcome: 'ANSWERED',
    answer: 'Invoices go out on the first business day [1]. An owner can change the contact [3].',
    sources: [
      { number: 1, documentId: 'doc-billing', documentTitle: 'Billing guide', sourceType: 'PDF', pageNumber: 2, excerpt: 'Invoices are issued monthly.' },
      { number: 3, documentId: 'doc-contact', documentTitle: 'Billing contact', sourceType: 'ARTICLE', pageNumber: null, excerpt: 'Owners edit the contact.' },
    ],
  };
  let ask: ReturnType<typeof vi.fn>;
  let fixture: ComponentFixture<AssistantPanel>;

  async function render(organization: AccountOrganization) {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), { provide: AssistantService, useValue: { ask } }],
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
  });

  it('explains what the assistant answers from, by role', async () => {
    await render(owner);
    expect(textOf(fixture)).toContain("Answers come only from Demo Support's published documents, internal ones included.");
    expect(textOf(fixture)).toContain('each question is answered on its own');
    expect(textOf(fixture)).toContain("Questions go to Google Gemini's free tier, so use demo data only.");
    expect(host().querySelector('#vd-assistant-history')).toBeNull();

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
    expect(ask).toHaveBeenCalledWith('org-1', 'When are invoices sent?', 'en');
    expect(box().value).toBe('');
    expect(textOf(fixture)).toContain('You asked When are invoices sent?');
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

  it('tells a customer there is no answer and offers a request; the staff get the library only', async () => {
    ask.mockResolvedValue({ outcome: 'NO_EVIDENCE', answer: null, sources: [] });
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

    expect(ask).toHaveBeenNthCalledWith(2, 'org-1', 'When are invoices sent?', 'en');
    expect(host().querySelector('.vd-assistant-answer')).not.toBeNull();
    // The failed attempt is replaced, so there is a single question and no menu of earlier ones.
    expect(host().querySelector('#vd-assistant-history')).toBeNull();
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

  it('lists the earlier questions of the session and opens one', async () => {
    ask.mockResolvedValueOnce(answered).mockResolvedValueOnce({ outcome: 'NO_EVIDENCE', answer: null, sources: [] });
    await render(owner);
    await askQuestion('When are invoices sent?');
    await askQuestion('Who is on call?');
    expect(textOf(fixture)).toContain("No answer in Demo Support's knowledge base");

    query<HTMLButtonElement>(fixture, '#vd-assistant-history').click();
    await settle(fixture);
    const items = [...query(fixture, '#vd-assistant-history-menu').querySelectorAll<HTMLElement>('[role="menuitemradio"]')];
    expect(items.map((item) => item.textContent?.trim())).toEqual(['Who is on call?', 'When are invoices sent?']);
    expect(items[0].getAttribute('aria-checked')).toBe('true');

    items[1].click();
    await settle(fixture);
    expect(textOf(fixture)).toContain('You asked When are invoices sent?');
    expect(host().querySelector('.vd-assistant-answer')).not.toBeNull();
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
});
