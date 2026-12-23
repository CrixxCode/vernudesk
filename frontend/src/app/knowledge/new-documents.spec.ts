import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { httpError, query, settle, submit, textOf, typeInto } from '../../testing/dom';
import { AccountOrganization } from '../organizations/organizations.service';
import { ActiveOrganization } from '../shell/active-organization';
import { ShellCrumb } from '../shell/shell-crumb';
import { KnowledgeService } from './knowledge.service';
import { NewArticlePage } from './new-article.page';
import { UploadPdfPage } from './upload-pdf.page';

const adminOrg: AccountOrganization = { id: 'org-1', slug: 'demo', name: 'Demo Support', role: 'OWNER' };
const agentOrg: AccountOrganization = { ...adminOrg, role: 'AGENT' };

function configure(page: unknown, organization: AccountOrganization, service: object) {
  TestBed.configureTestingModule({
    imports: [page as never],
    providers: [provideRouter([]), ActiveOrganization, ShellCrumb, { provide: KnowledgeService, useValue: service }],
  });
  TestBed.inject(ActiveOrganization).set(organization);
  return vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
}

describe('NewArticlePage', () => {
  let createArticle: ReturnType<typeof vi.fn>;

  async function render(organization: AccountOrganization) {
    const navigate = configure(NewArticlePage, organization, { createArticle });
    const fixture = TestBed.createComponent(NewArticlePage);
    await settle(fixture);
    return { fixture, navigate };
  }

  beforeEach(() => {
    createArticle = vi.fn().mockResolvedValue({ id: 'd-9' });
  });

  it('lists the missing fields, moves focus to the list and sends nothing', async () => {
    const { fixture } = await render(adminOrg);
    expect(TestBed.inject(ShellCrumb).detail()).toBe('New article');

    submit(fixture);
    await settle(fixture);

    const summary = query(fixture, '#new-article-errors');
    expect(summary.textContent).toContain('Enter a title.');
    expect(summary.textContent).toContain('Write the text of the article.');
    expect(document.activeElement).toBe(summary);
    expect(query(fixture, '#article-title').getAttribute('aria-invalid')).toBe('true');
    expect(createArticle).not.toHaveBeenCalled();
  });

  it('creates an internal draft by default and opens it with a notice', async () => {
    const { fixture, navigate } = await render(adminOrg);
    typeInto(fixture, '#article-title', '  Reset your password ');
    typeInto(fixture, '#article-body', 'Open the sign-in page.');
    await settle(fixture);
    expect(textOf(fixture)).toContain('22/200');

    submit(fixture);
    await settle(fixture);

    expect(createArticle).toHaveBeenCalledWith('org-1', { title: 'Reset your password', body: 'Open the sign-in page.', visibility: 'INTERNAL' });
    expect(navigate).toHaveBeenCalledWith(['/o', 'org-1', 'knowledge', 'd-9'], {
      state: { notice: 'Draft created. Publish it when it is ready.' },
    });
  });

  it('shares the article with customers when chosen', async () => {
    const { fixture } = await render(adminOrg);
    typeInto(fixture, '#article-title', 'Refunds');
    typeInto(fixture, '#article-body', 'Text');
    query<HTMLInputElement>(fixture, '#article-visibility-SHARED_WITH_CUSTOMERS').click();
    await settle(fixture);
    expect(textOf(fixture)).toContain('Staff and customers can read it.');

    submit(fixture);
    await settle(fixture);

    expect(createArticle).toHaveBeenCalledWith('org-1', expect.objectContaining({ visibility: 'SHARED_WITH_CUSTOMERS' }));
  });

  it('shows what the server refuses', async () => {
    createArticle.mockRejectedValue(httpError(403, 'Your role cannot do this.'));
    const { fixture, navigate } = await render(adminOrg);
    typeInto(fixture, '#article-title', 'T');
    typeInto(fixture, '#article-body', 'B');

    submit(fixture);
    await settle(fixture);

    expect(query(fixture, '[role=alert]').textContent).toContain('Your role cannot do this.');
    expect(navigate).not.toHaveBeenCalled();
  });

  it('explains to the staff that they cannot add documents, without a form', async () => {
    const { fixture } = await render(agentOrg);

    expect(fixture.nativeElement.querySelector('form')).toBeNull();
    expect(textOf(fixture)).toContain('Only owners and administrators add documents');
  });
});

describe('UploadPdfPage', () => {
  let uploadPdf: ReturnType<typeof vi.fn>;

  async function render(organization: AccountOrganization) {
    const navigate = configure(UploadPdfPage, organization, { uploadPdf });
    const fixture = TestBed.createComponent(UploadPdfPage);
    await settle(fixture);
    return { fixture, navigate };
  }

  function choose(fixture: Awaited<ReturnType<typeof render>>['fixture'], file: File) {
    const input = query<HTMLInputElement>(fixture, 'input[type=file]');
    Object.defineProperty(input, 'files', { value: [file], configurable: true });
    input.dispatchEvent(new Event('change'));
  }

  beforeEach(() => {
    uploadPdf = vi.fn().mockResolvedValue({ id: 'd-7' });
  });

  it('asks for a file before sending anything', async () => {
    const { fixture } = await render(adminOrg);

    submit(fixture);
    await settle(fixture);

    expect(query(fixture, '#upload-pdf-errors').textContent).toContain('Choose a PDF file.');
    expect(query(fixture, '#pdf-file').getAttribute('aria-invalid')).toBe('true');
    expect(uploadPdf).not.toHaveBeenCalled();
  });

  it('refuses a file that is not a PDF as soon as it is chosen', async () => {
    const { fixture } = await render(adminOrg);

    choose(fixture, new File(['x'], 'notes.docx'));
    await settle(fixture);

    expect(query(fixture, '#pdf-file-error').textContent).toContain('isn’t a PDF');
    expect(fixture.nativeElement.querySelector('.vd-file')).toBeNull();
  });

  it('uploads the PDF without a title when none is given, and opens it', async () => {
    const { fixture, navigate } = await render(adminOrg);
    const file = new File(['%PDF'], 'Billing guide.pdf');

    choose(fixture, file);
    await settle(fixture);
    expect(query<HTMLInputElement>(fixture, '#pdf-title').placeholder).toBe('Billing guide');
    expect(query(fixture, '.vd-file').textContent).toContain('Billing guide.pdf');

    submit(fixture);
    await settle(fixture);

    expect(uploadPdf).toHaveBeenCalledWith('org-1', { file, visibility: 'INTERNAL' });
    expect(navigate).toHaveBeenCalledWith(['/o', 'org-1', 'knowledge', 'd-7'], {
      state: { notice: 'PDF uploaded as a draft. Its text is being indexed.' },
    });
  });

  it('sends the title when given and shows a file the server refuses', async () => {
    uploadPdf.mockRejectedValue(httpError(413, 'A PDF can be at most 20 MB.'));
    const { fixture, navigate } = await render(adminOrg);
    choose(fixture, new File(['%PDF'], 'big.pdf'));
    typeInto(fixture, '#pdf-title', ' Annual report ');

    submit(fixture);
    await settle(fixture);

    expect(uploadPdf).toHaveBeenCalledWith('org-1', expect.objectContaining({ title: 'Annual report' }));
    expect(query(fixture, '[role=alert]').textContent).toContain('A PDF can be at most 20 MB.');
    expect(navigate).not.toHaveBeenCalled();
  });

  it('explains to the staff that they cannot add documents, without a form', async () => {
    const { fixture } = await render(agentOrg);

    expect(fixture.nativeElement.querySelector('form')).toBeNull();
    expect(textOf(fixture)).toContain('Only owners and administrators add documents');
  });
});
