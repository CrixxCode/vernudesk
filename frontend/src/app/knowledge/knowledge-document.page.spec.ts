import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { documentSummary } from '../../testing/knowledge';
import { httpError, query, settle, submit, textOf, typeInto } from '../../testing/dom';
import { AccountOrganization } from '../organizations/organizations.service';
import { ActiveOrganization } from '../shell/active-organization';
import { ShellCrumb } from '../shell/shell-crumb';
import { KnowledgeDocumentPage } from './knowledge-document.page';
import { INDEXING_POLL_MS } from './knowledge-rules';
import { DocumentDetails, KnowledgeService } from './knowledge.service';

function details(overrides: Partial<DocumentDetails> = {}): DocumentDetails {
  return {
    ...documentSummary(),
    body: 'Open the sign-in page.\n\nIf the email does not arrive, check your spam folder.',
    indexingError: null,
    indexedAt: '2026-12-21T10:14:00Z',
    ...overrides,
  };
}

const pdf = (overrides: Partial<DocumentDetails> = {}) =>
  details({
    id: 'd-2',
    type: 'PDF',
    title: 'Billing guide 2026',
    body: null,
    file: { filename: 'billing-guide.pdf', contentType: 'application/pdf', sizeBytes: 2_516_582 },
    ...overrides,
  });

describe('KnowledgeDocumentPage', () => {
  const adminOrg: AccountOrganization = { id: 'org-1', slug: 'demo', name: 'Demo Support', role: 'ADMIN' };
  const agentOrg: AccountOrganization = { ...adminOrg, role: 'AGENT' };
  const customerOrg: AccountOrganization = { ...adminOrg, role: 'CUSTOMER' };
  let service: Record<string, ReturnType<typeof vi.fn>>;
  let crumb: ShellCrumb;

  function configure(organization: AccountOrganization) {
    TestBed.configureTestingModule({
      imports: [KnowledgeDocumentPage],
      providers: [provideRouter([]), ActiveOrganization, ShellCrumb, { provide: KnowledgeService, useValue: service }],
    });
    TestBed.inject(ActiveOrganization).set(organization);
    crumb = TestBed.inject(ShellCrumb);
  }

  async function render(organization: AccountOrganization, documentId = 'd-1') {
    configure(organization);
    const fixture = TestBed.createComponent(KnowledgeDocumentPage);
    fixture.componentRef.setInput('documentId', documentId);
    await settle(fixture);
    return fixture;
  }
  type Fixture = Awaited<ReturnType<typeof render>>;
  const element = (fixture: Fixture) => fixture.nativeElement as HTMLElement;
  const click = async (fixture: Fixture, selector: string) => {
    query<HTMLButtonElement>(fixture, selector).click();
    await settle(fixture);
  };

  beforeEach(() => {
    service = {
      get: vi.fn().mockResolvedValue(details()),
      update: vi.fn(),
      replaceFile: vi.fn(),
      reindex: vi.fn().mockResolvedValue(undefined),
      delete: vi.fn().mockResolvedValue(undefined),
      fileUrl: vi.fn((organizationId: string, documentId: string) => `/files/${organizationId}/${documentId}`),
    };
  });

  afterEach(() => {
    history.replaceState(null, '');
    vi.useRealTimers();
  });

  it('shows an article in paragraphs with its settings to those who manage the library', async () => {
    const fixture = await render(adminOrg);

    expect(service['get']).toHaveBeenCalledWith('org-1', 'd-1');
    expect(query(fixture, '#doc-title').textContent?.trim()).toBe('Reset your password');
    expect(document.title).toBe('Reset your password · VernuDesk');
    expect(crumb.detail()).toBe('Reset your password');
    expect(element(fixture).querySelectorAll('.vd-doc-body p')).toHaveLength(2);
    expect(textOf(fixture)).toContain('created by Olivia Owner');
    const settings = query(fixture, 'aside[aria-label="Document settings"]');
    expect(settings.textContent).toContain('Visible to staff and customers.');
    expect(settings.textContent).toContain('Indexed');
    expect(query(fixture, '#doc-publication-toggle').textContent).toContain('Move to drafts');
    expect(query(fixture, '#doc-edit').textContent).toContain('Edit');
  });

  it('shows the staff the visibility but no settings, author or drafts state', async () => {
    service['get'].mockResolvedValue(details({ createdByName: null, createdByMembershipId: null, indexingStatus: null, indexedAt: null }));
    const fixture = await render(agentOrg);

    expect(textOf(fixture)).toContain('Shared with customers');
    expect(element(fixture).querySelector('aside')).toBeNull();
    expect(element(fixture).querySelector('#doc-edit')).toBeNull();
    expect(textOf(fixture)).not.toContain('created by');
    expect(textOf(fixture)).not.toContain('Published');
  });

  it('shows a customer the text alone', async () => {
    service['get'].mockResolvedValue(details({ createdByName: null, indexingStatus: null }));
    const fixture = await render(customerOrg);

    expect(query(fixture, '.vd-back').textContent).toContain('Help articles');
    expect(textOf(fixture)).not.toContain('Shared with customers');
    expect(element(fixture).querySelectorAll('.vd-doc-body p')).toHaveLength(2);
  });

  it('offers a PDF to download through the checked address, and to replace it to those who manage it', async () => {
    service['get'].mockResolvedValue(pdf());
    const fixture = await render(adminOrg, 'd-2');

    const download = query<HTMLAnchorElement>(fixture, '.vd-pdf-card a');
    expect(download.getAttribute('href')).toBe('/files/org-1/d-2');
    expect(download.getAttribute('download')).toBe('billing-guide.pdf');
    expect(query(fixture, '.vd-pdf-card').textContent).toContain('2.4');
    expect(query(fixture, '#doc-edit').textContent).toContain('Rename');

    service['replaceFile'].mockResolvedValue(pdf({ indexingStatus: 'PENDING' }));
    const input = query<HTMLInputElement>(fixture, '.vd-pdf-card input[type=file]');
    const file = new File(['%PDF'], 'new.pdf');
    Object.defineProperty(input, 'files', { value: [file], configurable: true });
    input.dispatchEvent(new Event('change'));
    await settle(fixture);

    expect(service['replaceFile']).toHaveBeenCalledWith('org-1', 'd-2', file);
    expect(query(fixture, '.vd-success-note').textContent).toContain('File replaced. The document will be indexed again.');
    expect(textOf(fixture)).toContain('Waiting to be indexed');
  });

  it('refuses a file that is not a PDF before sending it', async () => {
    service['get'].mockResolvedValue(pdf());
    const fixture = await render(adminOrg, 'd-2');

    const input = query<HTMLInputElement>(fixture, '.vd-pdf-card input[type=file]');
    Object.defineProperty(input, 'files', { value: [new File(['x'], 'notes.docx')], configurable: true });
    input.dispatchEvent(new Event('change'));
    await settle(fixture);

    expect(service['replaceFile']).not.toHaveBeenCalled();
    expect(query(fixture, '[role=alert]').textContent).toContain('isn’t a PDF');
  });

  it('publishes and moves to drafts sending every field unchanged but the publication', async () => {
    service['get'].mockResolvedValue(details({ publicationStatus: 'DRAFT' }));
    service['update'].mockResolvedValue(details({ publicationStatus: 'PUBLISHED' }));
    const fixture = await render(adminOrg);
    expect(textOf(fixture)).toContain('Only owners and administrators see drafts.');

    await click(fixture, '#doc-publication-toggle');

    expect(service['update']).toHaveBeenCalledWith('org-1', 'd-1', {
      title: 'Reset your password',
      body: details().body,
      visibility: 'SHARED_WITH_CUSTOMERS',
      publicationStatus: 'PUBLISHED',
    });
    expect(query(fixture, '.vd-success-note').textContent).toContain('Published.');
    expect(query(fixture, '#doc-publication-toggle').textContent).toContain('Move to drafts');
  });

  it('edits the title and text in place and warns that saving indexes again', async () => {
    service['update'].mockResolvedValue(details({ title: 'Reset a password', indexingStatus: 'PENDING' }));
    const fixture = await render(adminOrg);

    await click(fixture, '#doc-edit');
    expect(query<HTMLInputElement>(fixture, '#doc-edit-title').value).toBe('Reset your password');
    expect(textOf(fixture)).toContain('sends the document to be indexed again');

    typeInto(fixture, '#doc-edit-title', '  Reset a password ');
    submit(fixture, 'form[aria-label="Edit document"]');
    await settle(fixture);

    expect(service['update']).toHaveBeenCalledWith('org-1', 'd-1', expect.objectContaining({ title: 'Reset a password', body: details().body }));
    expect(element(fixture).querySelector('form[aria-label="Edit document"]')).toBeNull();
    expect(query(fixture, '#doc-title').textContent?.trim()).toBe('Reset a password');
    expect(query(fixture, '.vd-success-note').textContent).toContain('Changes saved. The document will be indexed again.');
  });

  it('closes the form without a request when nothing changed, and refuses an empty text', async () => {
    const fixture = await render(adminOrg);

    await click(fixture, '#doc-edit');
    submit(fixture, 'form[aria-label="Edit document"]');
    await settle(fixture);
    expect(service['update']).not.toHaveBeenCalled();
    expect(element(fixture).querySelector('form[aria-label="Edit document"]')).toBeNull();

    await click(fixture, '#doc-edit');
    typeInto(fixture, '#doc-edit-body', '   ');
    submit(fixture, 'form[aria-label="Edit document"]');
    await settle(fixture);
    expect(service['update']).not.toHaveBeenCalled();
    expect(query(fixture, '#doc-edit-body').getAttribute('aria-invalid')).toBe('true');
  });

  it('shows why indexing failed and tries again', async () => {
    service['get']
      .mockResolvedValueOnce(details({ indexingStatus: 'FAILED', indexingError: 'The PDF is encrypted.' }))
      .mockResolvedValueOnce(details({ indexingStatus: 'INDEXED' }));
    const fixture = await render(adminOrg);
    expect(textOf(fixture)).toContain('The PDF is encrypted.');

    await click(fixture, '#doc-reindex');

    expect(service['reindex']).toHaveBeenCalledWith('org-1', 'd-1');
    expect(query(fixture, '.vd-success-note').textContent).toContain('The document will be indexed again.');
  });

  it('asks before deleting, cancels with Escape and goes back to the library after deleting', async () => {
    const fixture = await render(adminOrg);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    await click(fixture, '#doc-delete');
    expect(query(fixture, '#doc-delete-text').textContent).toContain('Delete “Reset your password” for good?');
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    await settle(fixture);
    expect(element(fixture).querySelector('#doc-delete-panel')).toBeNull();
    expect(service['delete']).not.toHaveBeenCalled();

    await click(fixture, '#doc-delete');
    await click(fixture, '#doc-delete-confirm');

    expect(service['delete']).toHaveBeenCalledWith('org-1', 'd-1');
    expect(navigate).toHaveBeenCalledWith(['/o', 'org-1', 'knowledge'], { state: { notice: '“Reset your password” was deleted.' } });
  });

  it('shows the error of a refused change and reads the document again', async () => {
    service['update'].mockRejectedValue(httpError(400, 'The title must have between 1 and 200 characters.'));
    const fixture = await render(adminOrg);

    await click(fixture, '#doc-publication-toggle');

    expect(query(fixture, '[role=alert]').textContent).toContain('The title must have between 1 and 200 characters.');
    expect(service['get']).toHaveBeenCalledTimes(2);
  });

  it('says the same for a document that does not exist and one the account cannot read', async () => {
    service['get'].mockRejectedValue(httpError(404, 'The document was not found.'));
    const fixture = await render(customerOrg, 'd-9');

    expect(query(fixture, '#doc-title').textContent).toContain('This document isn’t available');
    expect(query(fixture, '.vd-empty a').textContent).toContain('Back to Help articles');
    expect(crumb.detail()).toBeNull();
  });

  it('offers to try again when the server cannot be reached', async () => {
    service['get'].mockRejectedValueOnce(httpError(0));
    const fixture = await render(agentOrg);

    await click(fixture, '.retry button');
    expect(query(fixture, '#doc-title').textContent?.trim()).toBe('Reset your password');
  });

  it('shows the notice it arrives with after creation', async () => {
    history.replaceState({ notice: 'Draft created. Publish it when it is ready.' }, '');
    const fixture = await render(adminOrg);

    expect(query(fixture, '.vd-success-note').textContent).toContain('Draft created.');
  });

  it('reads the document again while it is being indexed', async () => {
    vi.useFakeTimers();
    service['get'].mockResolvedValueOnce(details({ indexingStatus: 'PROCESSING' })).mockResolvedValueOnce(details({ indexingStatus: 'INDEXED' }));
    configure(adminOrg);
    const fixture = TestBed.createComponent(KnowledgeDocumentPage);
    fixture.componentRef.setInput('documentId', 'd-1');
    fixture.detectChanges();
    await vi.advanceTimersByTimeAsync(1);
    fixture.detectChanges();
    expect(textOf(fixture)).toContain('Reading the text');

    await vi.advanceTimersByTimeAsync(INDEXING_POLL_MS);
    fixture.detectChanges();
    expect(service['get']).toHaveBeenCalledTimes(2);
    expect(query(fixture, '.vd-indexing').textContent).toBe('Indexed');

    await vi.advanceTimersByTimeAsync(INDEXING_POLL_MS * 3);
    expect(service['get']).toHaveBeenCalledTimes(2);
  });
});
