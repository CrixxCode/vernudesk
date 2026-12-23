import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { KnowledgeService } from './knowledge.service';

describe('KnowledgeService', () => {
  let service: KnowledgeService;
  let http: HttpTestingController;
  const base = '/api/organizations/org%2F1/knowledge';

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(KnowledgeService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists the library and reads one document, encoding the ids in the address', async () => {
    const listing = service.list('org/1');
    http.expectOne({ method: 'GET', url: `${base}/documents` }).flush([]);
    expect(await listing).toEqual([]);

    const reading = service.get('org/1', 'd?1');
    http.expectOne({ method: 'GET', url: `${base}/documents/d%3F1` }).flush({ id: 'd?1' });
    await reading;
  });

  it('creates an article as JSON', async () => {
    const creating = service.createArticle('org/1', { title: 'T', body: 'B', visibility: 'INTERNAL' });
    const request = http.expectOne({ method: 'POST', url: `${base}/articles` });
    expect(request.request.body).toEqual({ title: 'T', body: 'B', visibility: 'INTERNAL' });
    request.flush({ id: 'd-1' });
    await creating;
  });

  it('uploads a PDF as a form, with the title only when given', async () => {
    const file = new File(['%PDF'], 'guide.pdf', { type: 'application/pdf' });
    const untitled = service.uploadPdf('org/1', { file, visibility: 'SHARED_WITH_CUSTOMERS' });
    const first = http.expectOne({ method: 'POST', url: `${base}/pdfs` });
    const form = first.request.body as FormData;
    expect((form.get('file') as File).name).toBe('guide.pdf');
    expect(form.has('title')).toBe(false);
    expect(form.get('visibility')).toBe('SHARED_WITH_CUSTOMERS');
    first.flush({ id: 'd-2' });
    await untitled;

    const titled = service.uploadPdf('org/1', { file, title: 'Billing guide', visibility: 'INTERNAL' });
    const second = http.expectOne({ method: 'POST', url: `${base}/pdfs` });
    expect((second.request.body as FormData).get('title')).toBe('Billing guide');
    second.flush({ id: 'd-3' });
    await titled;
  });

  it('replaces every field of a document at once', async () => {
    const changes = { title: 'T', body: null, visibility: 'INTERNAL' as const, publicationStatus: 'PUBLISHED' as const };
    const updating = service.update('org/1', 'd-1', changes);
    const request = http.expectOne({ method: 'PUT', url: `${base}/documents/d-1` });
    expect(request.request.body).toEqual(changes);
    request.flush({ id: 'd-1' });
    await updating;
  });

  it('replaces the file, reindexes and deletes', async () => {
    const replacing = service.replaceFile('org/1', 'd-1', new File(['%PDF'], 'new.pdf'));
    const put = http.expectOne({ method: 'PUT', url: `${base}/documents/d-1/file` });
    expect((put.request.body as FormData).get('file')).toBeInstanceOf(File);
    put.flush({ id: 'd-1' });
    await replacing;

    const reindexing = service.reindex('org/1', 'd-1');
    http.expectOne({ method: 'POST', url: `${base}/documents/d-1/indexing` }).flush(null, { status: 202, statusText: 'Accepted' });
    await reindexing;

    const deleting = service.delete('org/1', 'd-1');
    http.expectOne({ method: 'DELETE', url: `${base}/documents/d-1` }).flush(null, { status: 204, statusText: 'No Content' });
    await deleting;
  });

  it('gives the same-origin address the PDF downloads from', () => {
    expect(service.fileUrl('org/1', 'd 1')).toBe(`${base}/documents/d%201/file`);
  });
});
