import { activeLanguage, activeLocale } from '../i18n/language';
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
export const PDF_RULE = $localize`PDF up to 20\u00a0MB, with selectable text. Scanned pages without text can\u2019t be indexed.`;

export interface VisibilityInfo {
  short: string;
  long: string;
  icon: IconName;
  help: string;
}

export const VISIBILITY: Record<DocumentVisibility, VisibilityInfo> = {
  INTERNAL: {
    short: $localize`:Document visibility:Internal`,
    long: $localize`:Document visibility:Internal`,
    icon: 'lock',
    help: $localize`Only staff can read it.`,
  },
  SHARED_WITH_CUSTOMERS: {
    short: $localize`:Document visibility, short:Customers`,
    long: $localize`:Document visibility:Shared with customers`,
    icon: 'globe',
    help: $localize`Staff and customers can read it.`,
  },
};
export const VISIBILITIES: readonly DocumentVisibility[] = ['INTERNAL', 'SHARED_WITH_CUSTOMERS'];

export const PUBLICATION_LABELS: Record<PublicationStatus, string> = {
  PUBLISHED: $localize`:Publication status of a document:Published`,
  DRAFT: $localize`:Publication status of a document:Draft`,
};

export interface IndexingInfo {
  label: string;
  long: string;
  help: string;
}

export const INDEXING: Record<IndexingStatus, IndexingInfo> = {
  PENDING: {
    label: $localize`:Indexing status:Waiting`,
    long: $localize`Waiting to be indexed`,
    help: $localize`Indexing starts within a minute.`,
  },
  PROCESSING: {
    label: $localize`:Indexing status:Indexing`,
    long: $localize`:Indexing status:Indexing`,
    help: $localize`Reading the text and preparing it for the assistant.`,
  },
  INDEXED: {
    label: $localize`:Indexing status:Indexed`,
    long: $localize`:Indexing status:Indexed`,
    help: $localize`The assistant can use it while it is published.`,
  },
  FAILED: { label: $localize`:Indexing status:Failed`, long: $localize`Indexing failed`, help: '' },
};

/**
 * The reasons the backend records when indexing fails (knowledge.internal.IndexingFailure), in
 * English only. Each known one is shown in the interface language; an unknown one is shown as it
 * came in English and replaced by a general message in another language (ADR-0012).
 */
const INDEXING_FAILURES: readonly [RegExp, (count: string) => string][] = [
  [/^The file is not a readable PDF\.$/, () => $localize`The file is not a readable PDF.`],
  [/^The PDF is encrypted\.$/, () => $localize`The PDF is encrypted.`],
  [/^The PDF has more than (\d+) pages\.$/, (count) => $localize`The PDF has more than ${count}:count: pages.`],
  [
    /^The PDF has more than (\d+) characters of text\.$/,
    (count) => $localize`The PDF has more than ${count}:count: characters of text.`,
  ],
  [/^Reading the PDF took longer than (\d+) seconds\.$/, (count) => $localize`Reading the PDF took longer than ${count}:count: seconds.`],
  [/^The PDF has no text layer\.$/, () => $localize`The PDF has no text layer.`],
  [
    /^The embedding provider rejected the text of the document\.$/,
    () => $localize`The embedding provider rejected the text of the document.`,
  ],
  [/^Indexing failed after (\d+) attempts\.$/, (count) => $localize`Indexing failed after ${count}:count: attempts.`],
];

export function indexingFailureText(reason: string | null | undefined): string {
  const general = $localize`The document could not be indexed.`;
  if (!reason) {
    return general;
  }
  for (const [pattern, text] of INDEXING_FAILURES) {
    const match = pattern.exec(reason);
    if (match) {
      return text(match[1] ? new Intl.NumberFormat(activeLocale()).format(Number(match[1])) : '');
    }
  }
  return activeLanguage() === 'en' ? reason : general;
}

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
  { value: 'all', label: $localize`:Library filter:All`, matches: () => true },
  {
    value: 'published',
    label: $localize`:library filter|Tab of the library that shows the published documents:Published`,
    matches: (document) => document.publicationStatus === 'PUBLISHED',
  },
  { value: 'drafts', label: $localize`:Library filter:Drafts`, matches: (document) => document.publicationStatus === 'DRAFT' },
  {
    value: 'attention',
    label: $localize`:Library filter:Needs attention`,
    matches: (document) => document.indexingStatus === 'FAILED',
  },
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
  if (document.type !== 'PDF') {
    return $localize`:Document type:Article`;
  }
  return document.file ? `PDF · ${fileSize(document.file.sizeBytes)}` : 'PDF';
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
    return { file: null, error: $localize`${file.name}:file: isn\u2019t a PDF. Choose a file that ends in .pdf.` };
  }
  if (file.size === 0) {
    return { file: null, error: $localize`${file.name}:file: is empty. Choose another file.` };
  }
  if (file.size > PDF_MAX_BYTES) {
    return {
      file: null,
      error: $localize`${file.name}:file: is larger than 20\u00a0MB. Choose a smaller file, or split it in parts.`,
    };
  }
  return { file, error: null };
}

/** The title a PDF gets when none is given: its name without the extension. */
export function titleFromFile(name: string): string {
  return name.replace(/\.pdf$/i, '').slice(0, TITLE_MAX);
}
