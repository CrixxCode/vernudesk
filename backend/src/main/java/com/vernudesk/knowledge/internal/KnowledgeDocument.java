package com.vernudesk.knowledge.internal;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * An article or a PDF of an organization's knowledge base (VD-015, VD-S3-01). It starts as an
 * internal draft waiting to be indexed. {@code V8__knowledge.sql} guarantees that an article has a
 * text and no file, and a PDF a file under its organization's storage prefix and no text.
 *
 * <p>Visibility and publication decide who may read it; they are read from here when chunks are
 * retrieved, so changing them never needs reindexing. A change of title, text or file sends the
 * document back to {@code PENDING} and raises its indexing generation: chunks built from an older
 * content must not be kept (VD-S3-06). The indexer only stores its result while the document is
 * {@code PROCESSING} with the generation it started from (ADR-0010), so a run that started before
 * such a change can never finish, even if a newer run has started since.
 */
@Entity
@Table(schema = "knowledge", name = "knowledge_documents")
class KnowledgeDocument {

	static final int MAX_INDEXING_ERROR = 500;

	@Id
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@Column(name = "organization_id", nullable = false, updatable = false)
	private UUID organizationId;

	@Enumerated(EnumType.STRING)
	@Column(name = "document_type", nullable = false, updatable = false, length = 20)
	private DocumentType type;

	@Column(nullable = false, length = 200)
	private String title;

	private String body;

	@Column(name = "storage_key", length = 100)
	private String storageKey;

	@Column(name = "original_filename", length = 255)
	private String originalFilename;

	@Column(name = "content_type", length = 100)
	private String contentType;

	@Column(name = "size_bytes")
	private Long sizeBytes;

	private byte[] sha256;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private DocumentVisibility visibility;

	@Enumerated(EnumType.STRING)
	@Column(name = "publication_status", nullable = false, length = 20)
	private PublicationStatus publicationStatus;

	@Enumerated(EnumType.STRING)
	@Column(name = "indexing_status", nullable = false, length = 20)
	private IndexingStatus indexingStatus;

	@Column(name = "indexing_error", length = MAX_INDEXING_ERROR)
	private String indexingError;

	@Column(name = "indexed_at")
	private Instant indexedAt;

	@Column(name = "indexing_generation", nullable = false)
	private long indexingGeneration;

	@Column(name = "created_by_membership_id", nullable = false, updatable = false)
	private UUID createdByMembershipId;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected KnowledgeDocument() {
		// For JPA.
	}

	private KnowledgeDocument(UUID organizationId, UUID createdByMembershipId, DocumentType type, String title,
			DocumentVisibility visibility) {
		this.organizationId = Objects.requireNonNull(organizationId, "organizationId must not be null");
		this.createdByMembershipId = Objects.requireNonNull(createdByMembershipId,
				"createdByMembershipId must not be null");
		this.type = type;
		this.title = Objects.requireNonNull(title, "title must not be null");
		this.visibility = Objects.requireNonNull(visibility, "visibility must not be null");
		this.publicationStatus = PublicationStatus.DRAFT;
		this.indexingStatus = IndexingStatus.PENDING;
	}

	static KnowledgeDocument article(UUID organizationId, UUID createdByMembershipId, String title, String body,
			DocumentVisibility visibility) {
		var document = new KnowledgeDocument(organizationId, createdByMembershipId, DocumentType.ARTICLE, title,
				visibility);
		document.body = Objects.requireNonNull(body, "body must not be null");
		return document;
	}

	static KnowledgeDocument pdf(UUID organizationId, UUID createdByMembershipId, String title, StoredPdf file,
			DocumentVisibility visibility) {
		var document = new KnowledgeDocument(organizationId, createdByMembershipId, DocumentType.PDF, title,
				visibility);
		document.attach(file);
		return document;
	}

	/** New title and text of an article. */
	void editArticle(String title, String body) {
		requireType(DocumentType.ARTICLE, "Only an article has a text to edit.");
		this.title = Objects.requireNonNull(title, "title must not be null");
		this.body = Objects.requireNonNull(body, "body must not be null");
		requestIndexing();
	}

	void retitle(String title) {
		this.title = Objects.requireNonNull(title, "title must not be null");
		requestIndexing();
	}

	/** A new file for a PDF document; the caller deletes the old object from storage. */
	void replaceFile(StoredPdf file) {
		requireType(DocumentType.PDF, "Only a PDF document has a file to replace.");
		attach(file);
		requestIndexing();
	}

	void changeVisibility(DocumentVisibility visibility) {
		this.visibility = Objects.requireNonNull(visibility, "visibility must not be null");
	}

	void publish() {
		this.publicationStatus = PublicationStatus.PUBLISHED;
	}

	void unpublish() {
		this.publicationStatus = PublicationStatus.DRAFT;
	}

	/** Its chunks are out of date: index it again, from the start, as a new generation. */
	void requestIndexing() {
		this.indexingGeneration++;
		this.indexingStatus = IndexingStatus.PENDING;
		this.indexingError = null;
		this.indexedAt = null;
	}

	/**
	 * Starts an indexing run. A document already {@code PROCESSING} starts again: its previous run
	 * stopped without a result, for example because the process died (ADR-0010).
	 *
	 * @throws IllegalDocumentChangeException if the document is already indexed or failed
	 */
	void startIndexing() {
		if (indexingStatus != IndexingStatus.PENDING && indexingStatus != IndexingStatus.PROCESSING) {
			throw new IllegalDocumentChangeException(
					"Only a document waiting to be indexed can start, not one %s.".formatted(indexingStatus));
		}
		this.indexingStatus = IndexingStatus.PROCESSING;
	}

	/** Whether a run that started from this generation may still store its result. */
	boolean isIndexing(long generation) {
		return indexingStatus == IndexingStatus.PROCESSING && indexingGeneration == generation;
	}

	/**
	 * A chunk of the content being indexed.
	 *
	 * @throws IllegalDocumentChangeException unless an indexing run is in progress
	 */
	DocumentChunk chunk(int chunkIndex, String content, Integer pageNumber) {
		requireProcessing();
		return new DocumentChunk(organizationId, id, chunkIndex, content, pageNumber);
	}

	/** @throws IllegalDocumentChangeException if the content changed since the run started */
	void finishIndexing(Instant indexedAt) {
		requireProcessing();
		this.indexingStatus = IndexingStatus.INDEXED;
		this.indexedAt = Objects.requireNonNull(indexedAt, "indexedAt must not be null");
	}

	/**
	 * Records why indexing failed, shortened to what the column holds. The reason is shown to the
	 * people who manage the library: it must not contain secrets or the document's content.
	 *
	 * @throws IllegalDocumentChangeException if the content changed since the run started
	 */
	void failIndexing(String reason) {
		requireProcessing();
		var text = Objects.requireNonNull(reason, "reason must not be null").strip();
		if (text.isEmpty()) {
			throw new IllegalArgumentException("reason must not be blank");
		}
		this.indexingStatus = IndexingStatus.FAILED;
		this.indexingError = text.length() > MAX_INDEXING_ERROR ? text.substring(0, MAX_INDEXING_ERROR) : text;
	}

	/** Whether a customer of the organization may read it: published and shared. */
	boolean isReadableByCustomers() {
		return publicationStatus == PublicationStatus.PUBLISHED && visibility == DocumentVisibility.SHARED_WITH_CUSTOMERS;
	}

	private void attach(StoredPdf file) {
		Objects.requireNonNull(file, "file must not be null");
		this.storageKey = file.storageKey();
		this.originalFilename = file.originalFilename();
		this.contentType = StoredPdf.CONTENT_TYPE;
		this.sizeBytes = file.sizeBytes();
		this.sha256 = file.sha256();
	}

	private void requireType(DocumentType expected, String message) {
		if (type != expected) {
			throw new IllegalDocumentChangeException(message);
		}
	}

	private void requireProcessing() {
		if (indexingStatus != IndexingStatus.PROCESSING) {
			throw new IllegalDocumentChangeException(
					"No indexing run is in progress: the document is %s.".formatted(indexingStatus));
		}
	}

	UUID getId() {
		return id;
	}

	UUID getOrganizationId() {
		return organizationId;
	}

	DocumentType getType() {
		return type;
	}

	String getTitle() {
		return title;
	}

	String getBody() {
		return body;
	}

	String getStorageKey() {
		return storageKey;
	}

	String getOriginalFilename() {
		return originalFilename;
	}

	String getContentType() {
		return contentType;
	}

	Long getSizeBytes() {
		return sizeBytes;
	}

	byte[] getSha256() {
		return sha256 == null ? null : sha256.clone();
	}

	DocumentVisibility getVisibility() {
		return visibility;
	}

	PublicationStatus getPublicationStatus() {
		return publicationStatus;
	}

	IndexingStatus getIndexingStatus() {
		return indexingStatus;
	}

	String getIndexingError() {
		return indexingError;
	}

	Instant getIndexedAt() {
		return indexedAt;
	}

	long getIndexingGeneration() {
		return indexingGeneration;
	}

	UUID getCreatedByMembershipId() {
		return createdByMembershipId;
	}

	Instant getCreatedAt() {
		return createdAt;
	}

	Instant getUpdatedAt() {
		return updatedAt;
	}
}
