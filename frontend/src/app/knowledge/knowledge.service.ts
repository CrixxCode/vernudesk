import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

export type DocumentType = 'ARTICLE' | 'PDF';
export type DocumentVisibility = 'INTERNAL' | 'SHARED_WITH_CUSTOMERS';
export type PublicationStatus = 'DRAFT' | 'PUBLISHED';
export type IndexingStatus = 'PENDING' | 'PROCESSING' | 'INDEXED' | 'FAILED';

/** The stored PDF of a document; null for an article. */
export interface DocumentFile {
  filename: string;
  contentType: string;
  sizeBytes: number;
}

/**
 * A document of the library, as `GET …/knowledge/documents` returns it. The indexing status and
 * the author come only to those who manage the library (`knowledge:manage`); for everyone else
 * they are null.
 */
export interface DocumentSummary {
  id: string;
  type: DocumentType;
  title: string;
  file: DocumentFile | null;
  visibility: DocumentVisibility;
  publicationStatus: PublicationStatus;
  indexingStatus: IndexingStatus | null;
  createdByMembershipId: string | null;
  createdByName: string | null;
  createdAt: string;
  updatedAt: string;
}

/** One document with its text. The indexing details come only to those who manage the library. */
export interface DocumentDetails extends DocumentSummary {
  /** The article's text; null for a PDF. */
  body: string | null;
  indexingError: string | null;
  indexedAt: string | null;
}

export interface NewArticle {
  title: string;
  body: string;
  visibility: DocumentVisibility;
}

export interface NewPdf {
  file: File;
  /** Left out, the server uses the file name. */
  title?: string;
  visibility: DocumentVisibility;
}

/** Every field is required: the server replaces the document's title, text and settings at once. */
export interface DocumentChanges {
  title: string;
  /** Null for a PDF, which has no text. */
  body: string | null;
  visibility: DocumentVisibility;
  publicationStatus: PublicationStatus;
}

/**
 * The knowledge library of one organization (VD-S3-02 to VD-S3-06). The server authorizes every
 * call: only owners and administrators write or see drafts, the staff read published documents
 * and a customer only those shared with customers, whatever this client asks for.
 */
@Injectable({ providedIn: 'root' })
export class KnowledgeService {
  private readonly http = inject(HttpClient);

  /** The whole library the account can read, most recently updated first. */
  list(organizationId: string): Promise<DocumentSummary[]> {
    return firstValueFrom(this.http.get<DocumentSummary[]>(`${this.base(organizationId)}/documents`));
  }

  get(organizationId: string, documentId: string): Promise<DocumentDetails> {
    return firstValueFrom(this.http.get<DocumentDetails>(this.document(organizationId, documentId)));
  }

  /** A new article, as a draft. */
  createArticle(organizationId: string, article: NewArticle): Promise<DocumentDetails> {
    return firstValueFrom(this.http.post<DocumentDetails>(`${this.base(organizationId)}/articles`, article));
  }

  /** A new PDF document, as a draft. The server checks the content is a PDF of at most 20 MB. */
  uploadPdf(organizationId: string, pdf: NewPdf): Promise<DocumentDetails> {
    const form = new FormData();
    form.append('file', pdf.file, pdf.file.name);
    if (pdf.title) {
      form.append('title', pdf.title);
    }
    form.append('visibility', pdf.visibility);
    return firstValueFrom(this.http.post<DocumentDetails>(`${this.base(organizationId)}/pdfs`, form));
  }

  /** A new title or text sends the document to be indexed again; publication and visibility don't (VD-048). */
  update(organizationId: string, documentId: string, changes: DocumentChanges): Promise<DocumentDetails> {
    return firstValueFrom(this.http.put<DocumentDetails>(this.document(organizationId, documentId), changes));
  }

  replaceFile(organizationId: string, documentId: string, file: File): Promise<DocumentDetails> {
    const form = new FormData();
    form.append('file', file, file.name);
    return firstValueFrom(this.http.put<DocumentDetails>(`${this.document(organizationId, documentId)}/file`, form));
  }

  /** Index the document again, without changing it (202). */
  reindex(organizationId: string, documentId: string): Promise<void> {
    return firstValueFrom(this.http.post<void>(`${this.document(organizationId, documentId)}/indexing`, null));
  }

  /** For good: the file and the indexed text go with it (VD-045). */
  delete(organizationId: string, documentId: string): Promise<void> {
    return firstValueFrom(this.http.delete<void>(this.document(organizationId, documentId)));
  }

  /**
   * Where the PDF downloads from. Same origin, so the session cookie goes with it and the server
   * checks access before sending the bytes; there is no public link to a file.
   */
  fileUrl(organizationId: string, documentId: string): string {
    return `${this.document(organizationId, documentId)}/file`;
  }

  private base(organizationId: string): string {
    return `/api/organizations/${encodeURIComponent(organizationId)}/knowledge`;
  }

  private document(organizationId: string, documentId: string): string {
    return `${this.base(organizationId)}/documents/${encodeURIComponent(documentId)}`;
  }
}
