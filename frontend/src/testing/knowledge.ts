import { DocumentSummary } from '../app/knowledge/knowledge.service';

/** A document of the library as the API lists it, for tests. */
export function documentSummary(overrides: Partial<DocumentSummary> = {}): DocumentSummary {
  return {
    id: 'd-1',
    type: 'ARTICLE',
    title: 'Reset your password',
    file: null,
    visibility: 'SHARED_WITH_CUSTOMERS',
    publicationStatus: 'PUBLISHED',
    indexingStatus: 'INDEXED',
    createdByMembershipId: 'm-owner',
    createdByName: 'Olivia Owner',
    createdAt: '2026-12-20T09:00:00Z',
    updatedAt: '2026-12-21T09:00:00Z',
    ...overrides,
  };
}
