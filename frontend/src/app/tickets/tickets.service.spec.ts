import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { TicketsService } from './tickets.service';

describe('TicketsService', () => {
  let service: TicketsService;
  let http: HttpTestingController;
  const base = '/api/organizations/org%2F1/tickets';

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(TicketsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('encodes the ids it puts in the address', async () => {
    const reading = service.get('org/1', 't?1');
    http.expectOne(`${base}/t%3F1`).flush({ id: 't?1' });
    await reading;
  });

  it('lists with only the filters it is given', async () => {
    const all = service.list('org/1');
    http.expectOne((request) => request.url === base && request.params.keys().length === 0).flush({ items: [] });
    await all;

    const filtered = service.list('org/1', { status: 'OPEN', assignee: 'ME', q: '100% sure', page: 2, size: 25 });
    const request = http.expectOne((candidate) => candidate.url === base);
    expect(request.request.urlWithParams).toBe(`${base}?status=OPEN&assignee=ME&q=100%25%20sure&page=2&size=25`);
    request.flush({ items: [] });
    await filtered;

    const blank = service.list('org/1', { status: 'ALL', q: '' });
    const blankRequest = http.expectOne((candidate) => candidate.url === base);
    expect(blankRequest.request.params.keys()).toEqual(['status']);
    blankRequest.flush({ items: [] });
    await blank;
  });

  it('sends the priority only when given', async () => {
    const customer = service.create('org/1', { subject: 'S', description: 'D' });
    const request = http.expectOne({ method: 'POST', url: base });
    expect(request.request.body).toEqual({ subject: 'S', description: 'D' });
    request.flush({});
    await customer;
  });

  it('assigns by membership and unassigns with DELETE', async () => {
    const assigning = service.assign('org/1', 't1', 'm-2');
    const assign = http.expectOne({ method: 'PUT', url: `${base}/t1/assignee` });
    expect(assign.request.body).toEqual({ membershipId: 'm-2' });
    assign.flush({});
    await assigning;

    const unassigning = service.unassign('org/1', 't1');
    http.expectOne({ method: 'DELETE', url: `${base}/t1/assignee` }).flush({});
    await unassigning;
  });

  it('changes the status and the priority with their own requests', async () => {
    const status = service.changeStatus('org/1', 't1', 'RESOLVED');
    const statusRequest = http.expectOne({ method: 'PUT', url: `${base}/t1/status` });
    expect(statusRequest.request.body).toEqual({ status: 'RESOLVED' });
    statusRequest.flush({});
    const priority = service.changePriority('org/1', 't1', 'HIGH');
    const request = http.expectOne({ method: 'PUT', url: `${base}/t1/priority` });
    expect(request.request.body).toEqual({ priority: 'HIGH' });
    request.flush({});
    await Promise.all([status, priority]);
  });

  it('posts comments with their visibility', async () => {
    const commenting = service.comment('org/1', 't1', 'Hello', 'INTERNAL');
    const request = http.expectOne({ method: 'POST', url: `${base}/t1/comments` });
    expect(request.request.body).toEqual({ body: 'Hello', visibility: 'INTERNAL' });
    request.flush({});
    await commenting;
  });

  it('uploads files as multipart, to the ticket or to a comment', async () => {
    const files = [new File(['a'], 'a.txt'), new File(['b'], 'b.pdf')];
    const toTicket = service.upload('org/1', 't1', files);
    const ticketRequest = http.expectOne((request) => request.url === `${base}/t1/attachments` && !request.params.has('commentId'));
    const form = ticketRequest.request.body as FormData;
    expect(form.getAll('files').map((entry) => (entry as File).name)).toEqual(['a.txt', 'b.pdf']);
    ticketRequest.flush([]);
    await toTicket;

    const toComment = service.upload('org/1', 't1', files, 'c-9');
    const commentRequest = http.expectOne((request) => request.url === `${base}/t1/attachments`);
    expect(commentRequest.request.params.get('commentId')).toBe('c-9');
    commentRequest.flush([]);
    await toComment;
  });

  it('downloads through the API, never from a direct file address', () => {
    expect(service.contentUrl('org/1', 't1', 'a 1')).toBe(`${base}/t1/attachments/a%201/content`);
  });
});
