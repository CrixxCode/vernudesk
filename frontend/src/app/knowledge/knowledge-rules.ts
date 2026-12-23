import { IconName } from '../shared/icon';
import { fileSize } from '../tickets/ticket-rules';
import { DocumentSummary, DocumentVisibility, IndexingStatus, PublicationStatus } from './knowledge.service';

/**
 * What the library screens offer, mirroring the rules the backend enforces (VD-S3-02 to
 * VD-S3-06). The server stays the authority: it answers 400 or 413 to a document it rejects and
 * 404 to one the account can't read, whatever this file says.
 */

export const TITLE_MAX = 200;
export const BODY_MAX = 100_000;
export const PDF_MAX_BYTES = 20 * 1024 * 1024;
export const PDF_RULE = 'PDF up to 20\u00a0MB, with selectable text. Scanned pages without text can\u2019t be indexed.';

export interface VisibilityInfo {
  short: string;
  long: string;
  icon: IconName;
  help: string;
}

export const VISIBILITY: Record<DocumentVisibility, VisibilityInfo> = {
  INTERNAL: { short: 'Internal', long: 'Internal', icon: 'lock', help: 'Only staff can read it.' },
  SHARED_WITH_CUSTOMERS: {
    short: 'Customers',
    long: 'Shared with customers',
    icon: 'globe',
    help: 'Staff and customers can read it.',
  },
};
export const VISIBILITIES: readonly DocumentVisibility[] = ['INTERNAL', 'SHARED_WITH_CUSTOMERS'];

export const PUBLICATION_LABELS: Record<PublicationStatus, string> = { PUBLISHED: 'Published', DRAFT: 'Draft' };

export interface IndexingInfo {
  label: string;
  long: string;
  help: string;
}

export const INDEXING: Record<IndexingStatus, IndexingInfo> = {
  PENDING: { label: 'Waiting', long: 'Waiting to be indexed', help: 'Indexing starts within a minute.' },
  PROCESSING: { label: 'Indexing', long: 'Indexing', help: 'Reading the text and preparing it for the assistant.' },
  INDEXED: { label: 'Indexed', long: 'Indexed', help: 'The assistant can use it while it is published.' },
  FAILED: { label: 'Failed', long: 'Indexing failed', help: '' },
};

/** How often a screen reads the library again while a document is being indexed. */
export const INDEXING_POLL_MS = 4000;

/** What the document page shows when it opens after creation. */
export interface CreatedDocumentState {
  notice?: string;
}

/** What the library shows when it opens after a document was deleted. */
export interface LibraryArrivalState {
  notice?: string;
}

/** A required text that isn't only spaces. */
export function notBlank(control: { value: string }): { blank: true } | null {
  return control.value && !control.value.trim() ? { blank: true } : null;
}

/** Still on its way: the screens ask again every few seconds to show the progress. */
export function isIndexing(status: IndexingStatus | null): boolean {
  return status === 'PENDING' || status === 'PROCESSING';
}

export type LibraryFilter = 'all' | 'published' | 'drafts' | 'attention';

export interface LibraryFilterOption {
  value: LibraryFilter;
  label: string;
  matches: (document: DocumentSummary) => boolean;
}

/** Only for those who manage the library: the rest only ever see published documents. */
export const LIBRARY_FILTERS: readonly LibraryFilterOption[] = [
  { value: 'all', label: 'All', matches: () => true },
  { value: 'published', label: 'Published', matches: (document) => document.publicationStatus === 'PUBLISHED' },
  { value: 'drafts', label: 'Drafts', matches: (document) => document.publicationStatus === 'DRAFT' },
  { value: 'attention', label: 'Needs attention', matches: (document) => document.indexingStatus === 'FAILED' },
];

export function isLibraryFilter(value: unknown): value is LibraryFilter {
  return LIBRARY_FILTERS.some((filter) => filter.value === value);
}

/** Documents whose title contains the search, ignoring case and accents. */
export function matchesTitle(document: DocumentSummary, search: string): boolean {
  const wanted = fold(search.trim());
  return !wanted || fold(document.title).includes(wanted);
}

function fold(text: string): string {
  return text.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase();
}

/** "Article" or "PDF · 2.4 MB", under a title. */
export function typeLine(document: Pick<DocumentSummary, 'type' | 'file'>): string {
  return document.type === 'PDF' && document.file ? `PDF · ${fileSize(document.file.sizeBytes)}` : document.type === 'PDF' ? 'PDF' : 'Article';
}

/** Plain text in paragraphs separated by a blank line; single line breaks stay inside a paragraph. */
export function paragraphsOf(text: string | null): string[] {
  return (text ?? '')
    .split(/\r?\n\s*\r?\n/)
    .map((paragraph) => paragraph.trim())
    .filter(Boolean);
}

export interface PdfCheck {
  file: File | null;
  error: string | null;
}

/**
 * A first check in the browser, so a wrong file is caught before sending. Only by name and size:
 * the server reads the content and refuses anything that isn't a PDF.
 */
export function checkPdf(file: File | undefined): PdfCheck {
  if (!file) {
    return { file: null, error: null };
  }
  if (!/\.pdf$/i.test(file.name)) {
    return { file: null, error: `${file.name} isn\u2019t a PDF. Choose a file that ends in .pdf.` };
  }
  if (file.size === 0) {
    return { file: null, error: `${file.name} is empty. Choose another file.` };
  }
  if (file.size > PDF_MAX_BYTES) {
    return { file: null, error: `${file.name} is larger than 20\u00a0MB. Choose a smaller file, or split it in parts.` };
  }
  return { file, error: null };
}

/** The title a PDF gets when none is given: its name without the extension. */
export function titleFromFile(name: string): string {
  return name.replace(/\.pdf$/i, '').slice(0, TITLE_MAX);
}
