import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { documentSummary } from '../../testing/knowledge';
import { httpError, query, settle, textOf, typeInto } from '../../testing/dom';
import { AccountOrganization } from '../organizations/organizations.service';
import { ActiveOrganization } from '../shell/active-organization';
import { INDEXING_POLL_MS } from './knowledge-rules';
import { KnowledgePage } from './knowledge.page';
import { DocumentSummary, KnowledgeService } from './knowledge.service';

describe('KnowledgePage', () => {
  const adminOrg: AccountOrganization = { id: 'org-1', slug: 'demo', name: 'Demo Support', role: 'ADMIN' };
  const agentOrg: AccountOrganization = { ...adminOrg, role: 'AGENT' };
  const customerOrg: AccountOrganization = { ...adminOrg, role: 'CUSTOMER' };
  const library: DocumentSummary[] = [
    documentSummary({ id: 'd-1', title: 'Reset your password' }),
    documentSummary({
      id: 'd-2',
      type: 'PDF',
      title: 'Billing guide 2026',
      file: { filename: 'billing.pdf', contentType: 'application/pdf', sizeBytes: 2_516_582 },
      visibility: 'INTERNAL',
    }),
    documentSummary({ id: 'd-3', title: 'Export your requests', publicationStatus: 'DRAFT', indexingStatus: 'INDEXED' }),
    documentSummary({ id: 'd-4', title: 'On-call runbook', indexingStatus: 'FAILED', visibility: 'INTERNAL' }),
  ];
  let list: ReturnType<typeof vi.fn>;

  async function render(organization: AccountOrganization, address = '/') {
    TestBed.configureTestingModule({
      imports: [KnowledgePage],
      providers: [provideRouter([]), ActiveOrganization, { provide: KnowledgeService, useValue: { list } }],
    });
    await TestBed.inject(Router).navigateByUrl(address);
    TestBed.inject(ActiveOrganization).set(organization);
    const fixture = TestBed.createComponent(KnowledgePage);
    await settle(fixture);
    return fixture;
  }
  type Fixture = Awaited<ReturnType<typeof render>>;

  const element = (fixture: Fixture) => fixture.nativeElement as HTMLElement;
  const headers = (fixture: Fixture) => [...element(fixture).querySelectorAll('th')].map((cell) => cell.textContent?.trim());
  const titles = (fixture: Fixture) => [...element(fixture).querySelectorAll('tbody tr a')].map((link) => link.textContent?.trim());
  const filterButtons = (fixture: Fixture) => [...element(fixture).querySelectorAll<HTMLButtonElement>('[aria-label=Show] button')];

  beforeEach(() => {
    list = vi.fn().mockResolvedValue(library);
  });

  afterEach(() => {
    history.replaceState(null, '');
    vi.useRealTimers();
  });

  it('shows the whole library with its status and indexing to those who manage it', async () => {
    const fixture = await render(adminOrg);

    expect(list).toHaveBeenCalledWith('org-1');
    expect(query(fixture, 'h1').textContent).toContain('Knowledge');
    expect(headers(fixture)).toEqual(['Title', 'Visibility', 'Status', 'Indexing', 'Updated']);
    expect(titles(fixture)).toEqual(['Reset your password', 'Billing guide 2026', 'Export your requests', 'On-call runbook']);
    expect(textOf(fixture)).toContain('PDF · 2.4');
    expect(textOf(fixture)).toContain('Draft');
    expect(textOf(fixture)).toContain('Failed');
    expect(filterButtons(fixture).map((button) => button.textContent?.replace(/\s+/g, ' ').trim())).toEqual([
      'All 4',
      'Published 3',
      'Drafts 1',
      'Needs attention 1',
    ]);
  });

  it('filters by publication and failed indexing, keeping the filter in the address', async () => {
    const fixture = await render(adminOrg);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate');

    filterButtons(fixture)[2].click();
    await settle(fixture);
    expect(titles(fixture)).toEqual(['Export your requests']);
    expect(filterButtons(fixture)[2].getAttribute('aria-pressed')).toBe('true');
    expect(navigate).toHaveBeenCalledWith([], expect.objectContaining({ queryParams: { filter: 'drafts', q: null }, replaceUrl: true }));

    filterButtons(fixture)[3].click();
    await settle(fixture);
    expect(titles(fixture)).toEqual(['On-call runbook']);
  });

  it('opens on the filter and search the address asks for', async () => {
    const fixture = await render(adminOrg, '/?filter=published&q=guide');

    expect(titles(fixture)).toEqual(['Billing guide 2026']);
    expect(query<HTMLInputElement>(fixture, '#knowledge-search').value).toBe('guide');
  });

  it('says when a filter has nothing and offers to show everything', async () => {
    list.mockResolvedValue([documentSummary()]);
    const fixture = await render(adminOrg, '/?filter=attention');

    expect(textOf(fixture)).toContain('Nothing needs attention');
    query<HTMLButtonElement>(fixture, '.vd-empty button').click();
    await settle(fixture);
    expect(titles(fixture)).toEqual(['Reset your password']);
  });

  it('shows the staff title, visibility and date, without filters', async () => {
    const fixture = await render(agentOrg);

    expect(headers(fixture)).toEqual(['Title', 'Visibility', 'Updated']);
    expect(filterButtons(fixture)).toHaveLength(0);
    expect(textOf(fixture)).not.toContain('Draft');
  });

  it('names the library Help articles for a customer, with titles and dates only', async () => {
    list.mockResolvedValue([library[0]]);
    const fixture = await render(customerOrg);

    expect(query(fixture, 'h1').textContent).toContain('Help articles');
    expect(headers(fixture)).toEqual(['Title', 'Updated']);
    expect(textOf(fixture)).toContain('Answers Demo Support shares with you.');
  });

  it('searches titles in the browser and offers to clear a search that finds nothing', async () => {
    const fixture = await render(agentOrg);

    typeInto(fixture, '#knowledge-search', 'RUNBOOK');
    await settle(fixture);
    expect(titles(fixture)).toEqual(['On-call runbook']);
    expect(element(fixture).querySelector('[role=status]')?.textContent).toContain('1 document');

    typeInto(fixture, '#knowledge-search', 'printer');
    await settle(fixture);
    expect(textOf(fixture)).toContain('No documents match');
    query<HTMLButtonElement>(fixture, '.vd-empty button').click();
    await settle(fixture);
    expect(titles(fixture)).toHaveLength(4);
    expect(list).toHaveBeenCalledTimes(1);
  });

  it('invites those who manage an empty library to write or upload', async () => {
    list.mockResolvedValue([]);
    const fixture = await render(adminOrg);

    expect(textOf(fixture)).toContain('Your library is empty');
    expect(query(fixture, '.vd-empty a[href="/new"]').textContent).toContain('New article');
    expect(query(fixture, '.vd-empty a[href="/upload"]').textContent).toContain('Upload PDF');
    expect(element(fixture).querySelector('#knowledge-search')).toBeNull();
  });

  it('tells the staff and customers that nothing is published yet', async () => {
    list.mockResolvedValue([]);
    const agent = await render(agentOrg);
    expect(textOf(agent)).toContain('Nothing published yet');
    expect(agent.nativeElement.querySelector('.vd-empty a')).toBeNull();

    TestBed.resetTestingModule();
    const customer = await render(customerOrg);
    expect(textOf(customer)).toContain('No help articles yet');
  });

  it('offers to try again when the library cannot be read', async () => {
    list.mockRejectedValueOnce(httpError(0));
    const fixture = await render(adminOrg);
    expect(query(fixture, '[role=alert]').textContent).toContain("We couldn't reach VernuDesk");

    query<HTMLButtonElement>(fixture, '.retry button').click();
    await settle(fixture);
    expect(titles(fixture)).toHaveLength(4);
  });

  it('opens a document with a click anywhere on its row', async () => {
    const fixture = await render(adminOrg);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    (element(fixture).querySelectorAll('tbody tr')[1].querySelector('td:last-child') as HTMLElement).click();

    expect(navigate).toHaveBeenCalledWith(['/o', 'org-1', 'knowledge', 'd-2']);
  });

  it('shows the notice it arrives with, such as a deleted document', async () => {
    history.replaceState({ notice: '“Old policy” was deleted.' }, '');
    const fixture = await render(adminOrg);

    expect(query(fixture, '.vd-success-note').textContent).toContain('“Old policy” was deleted.');
  });

  it('reads the library again while a document is being indexed, and stops once it is done', async () => {
    vi.useFakeTimers();
    list
      .mockResolvedValueOnce([documentSummary({ indexingStatus: 'PROCESSING' })])
      .mockResolvedValueOnce([documentSummary({ indexingStatus: 'INDEXED' })]);
    TestBed.configureTestingModule({
      imports: [KnowledgePage],
      providers: [provideRouter([]), ActiveOrganization, { provide: KnowledgeService, useValue: { list } }],
    });
    TestBed.inject(ActiveOrganization).set(adminOrg);
    const fixture = TestBed.createComponent(KnowledgePage);
    fixture.detectChanges();
    await vi.advanceTimersByTimeAsync(1);
    fixture.detectChanges();
    expect(query(fixture, '.vd-indexing').textContent).toBe('Indexing');

    await vi.advanceTimersByTimeAsync(INDEXING_POLL_MS);
    fixture.detectChanges();
    expect(list).toHaveBeenCalledTimes(2);
    expect(query(fixture, '.vd-indexing').textContent).toBe('Indexed');

    await vi.advanceTimersByTimeAsync(INDEXING_POLL_MS * 3);
    expect(list).toHaveBeenCalledTimes(2);
  });

  it('does not poll for those who cannot see the indexing', async () => {
    vi.useFakeTimers();
    list.mockResolvedValue([documentSummary({ indexingStatus: 'PENDING' })]);
    TestBed.configureTestingModule({
      imports: [KnowledgePage],
      providers: [provideRouter([]), ActiveOrganization, { provide: KnowledgeService, useValue: { list } }],
    });
    TestBed.inject(ActiveOrganization).set(agentOrg);
    const fixture = TestBed.createComponent(KnowledgePage);
    fixture.detectChanges();
    await vi.advanceTimersByTimeAsync(INDEXING_POLL_MS * 3);
    expect(list).toHaveBeenCalledTimes(1);
  });
});
