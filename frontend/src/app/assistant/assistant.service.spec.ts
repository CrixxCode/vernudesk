import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { AssistantService } from './assistant.service';

function setUp(): { service: AssistantService; http: HttpTestingController } {
  TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
  return { service: TestBed.inject(AssistantService), http: TestBed.inject(HttpTestingController) };
}

describe('AssistantService', () => {
  it('posts the question and the language, encoding the organization in the address', async () => {
    const { service, http } = setUp();

    const asking = service.ask('org/1', 'When are invoices sent?', 'es');
    const request = http.expectOne({ method: 'POST', url: '/api/organizations/org%2F1/assistant/questions' });
    expect(request.request.body).toEqual({ question: 'When are invoices sent?', language: 'es' });
    request.flush({ outcome: 'NO_EVIDENCE', answer: null, sources: [], conversationId: 'c-1' });

    expect(await asking).toEqual({ outcome: 'NO_EVIDENCE', answer: null, sources: [], conversationId: 'c-1' });
    http.verify();
  });

  it('sends the conversation it continues, never the earlier turns', async () => {
    const { service, http } = setUp();

    const asking = service.ask('org-1', 'And after that?', 'en', 'c-1');
    const request = http.expectOne('/api/organizations/org-1/assistant/questions');
    expect(request.request.body).toEqual({ question: 'And after that?', language: 'en', conversationId: 'c-1' });
    request.flush({ outcome: 'CONVERSATION', answer: 'Hi!', sources: [], conversationId: 'c-1' });

    expect((await asking).outcome).toBe('CONVERSATION');
    http.verify();
  });

  it('lists, opens and deletes the saved conversations', async () => {
    const { service, http } = setUp();

    const listing = service.conversations('org/1');
    http.expectOne({ method: 'GET', url: '/api/organizations/org%2F1/assistant/conversations' }).flush([]);
    expect(await listing).toEqual([]);

    const opening = service.conversation('org-1', 'c/1');
    const detail = { id: 'c/1', title: 'Refunds', createdAt: '', lastMessageAt: '', turns: [] };
    http.expectOne({ method: 'GET', url: '/api/organizations/org-1/assistant/conversations/c%2F1' }).flush(detail);
    expect(await opening).toEqual(detail);

    const deleting = service.deleteConversation('org-1', 'c-1');
    http.expectOne({ method: 'DELETE', url: '/api/organizations/org-1/assistant/conversations/c-1' }).flush(null, { status: 204, statusText: 'No Content' });
    await deleting;

    const deletingAll = service.deleteConversations('org-1');
    http.expectOne({ method: 'DELETE', url: '/api/organizations/org-1/assistant/conversations' }).flush(null, { status: 204, statusText: 'No Content' });
    await deletingAll;
    http.verify();
  });
});
