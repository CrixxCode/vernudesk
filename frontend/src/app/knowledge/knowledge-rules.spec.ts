import {
  LIBRARY_FILTERS,
  PDF_MAX_BYTES,
  checkPdf,
  isIndexing,
  isLibraryFilter,
  matchesTitle,
  paragraphsOf,
  titleFromFile,
  typeLine,
} from './knowledge-rules';
import { documentSummary } from '../../testing/knowledge';
import { DocumentSummary } from './knowledge.service';

/** A file of a given size without allocating it. */
function fileOf(name: string, size: number): File {
  const file = new File([''], name);
  Object.defineProperty(file, 'size', { value: size });
  return file;
}

describe('knowledge rules', () => {
  it('filters the library by publication and by failed indexing', () => {
    const matches = (value: string, document: DocumentSummary) =>
      LIBRARY_FILTERS.find((filter) => filter.value === value)!.matches(document);
    const draft = documentSummary({ publicationStatus: 'DRAFT', indexingStatus: 'PENDING' });
    const failed = documentSummary({ indexingStatus: 'FAILED' });

    expect(matches('all', draft)).toBe(true);
    expect(matches('published', draft)).toBe(false);
    expect(matches('drafts', draft)).toBe(true);
    expect(matches('attention', failed)).toBe(true);
    expect(matches('attention', draft)).toBe(false);
    expect(isLibraryFilter('drafts')).toBe(true);
    expect(isLibraryFilter('everything')).toBe(false);
  });

  it('searches titles ignoring case and accents', () => {
    const document = documentSummary({ title: 'Política de reembolsos' });
    expect(matchesTitle(document, 'POLITICA')).toBe(true);
    expect(matchesTitle(document, '  reembolsos ')).toBe(true);
    expect(matchesTitle(document, 'factura')).toBe(false);
    expect(matchesTitle(document, '')).toBe(true);
  });

  it('says which documents are still being indexed', () => {
    expect(isIndexing('PENDING')).toBe(true);
    expect(isIndexing('PROCESSING')).toBe(true);
    expect(isIndexing('INDEXED')).toBe(false);
    expect(isIndexing('FAILED')).toBe(false);
    expect(isIndexing(null)).toBe(false);
  });

  it('describes the type under a title', () => {
    expect(typeLine(documentSummary())).toBe('Article');
    expect(typeLine(documentSummary({ type: 'PDF', file: { filename: 'a.pdf', contentType: 'application/pdf', sizeBytes: 2_516_582 } }))).toBe(
      'PDF · 2.4\u00a0MB',
    );
  });

  it('splits plain text in paragraphs at blank lines', () => {
    expect(paragraphsOf('First line\nsame paragraph\n\nSecond\r\n  \r\nThird\n\n\n')).toEqual([
      'First line\nsame paragraph',
      'Second',
      'Third',
    ]);
    expect(paragraphsOf(null)).toEqual([]);
  });

  it('accepts only non-empty .pdf files of at most 20 MB', () => {
    expect(checkPdf(undefined)).toEqual({ file: null, error: null });
    expect(checkPdf(fileOf('notes.docx', 10)).error).toContain('isn’t a PDF');
    expect(checkPdf(fileOf('empty.pdf', 0)).error).toContain('is empty');
    expect(checkPdf(fileOf('huge.PDF', PDF_MAX_BYTES + 1)).error).toContain('larger than 20');
    const ok = fileOf('guide.PDF', PDF_MAX_BYTES);
    expect(checkPdf(ok)).toEqual({ file: ok, error: null });
  });

  it('takes a title from the file name, as the server does', () => {
    expect(titleFromFile('Billing guide.pdf')).toBe('Billing guide');
    expect(titleFromFile('x'.repeat(300) + '.pdf')).toHaveLength(200);
  });
});
