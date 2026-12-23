import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { AssistantService } from './assistant.service';

describe('AssistantService', () => {
  it('posts the question and the language, encoding the organization in the address', async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const service = TestBed.inject(AssistantService);
    const http = TestBed.inject(HttpTestingController);

    const asking = service.ask('org/1', 'When are invoices sent?', 'es');
    const request = http.expectOne({ method: 'POST', url: '/api/organizations/org%2F1/assistant/questions' });
    expect(request.request.body).toEqual({ question: 'When are invoices sent?', language: 'es' });
    request.flush({ outcome: 'NO_EVIDENCE', answer: null, sources: [] });

    expect(await asking).toEqual({ outcome: 'NO_EVIDENCE', answer: null, sources: [] });
    http.verify();
  });
});
