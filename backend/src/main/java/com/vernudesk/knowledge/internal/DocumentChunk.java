package com.vernudesk.knowledge.internal;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A piece of a document's text, the unit that retrieval returns with a reference to its source
 * (VD-015, VD-S3-01). It keeps the organization and the document, through a composite foreign
 * key, and its position; who may read it is decided by its document. Chunks are never edited:
 * reindexing replaces them, and deleting the document deletes them. Its vector lives in
 * {@code knowledge_chunk_embeddings} ({@link ChunkEmbeddingStore}, VD-S3-05) and goes with it.
 */
@Entity
@Table(schema = "knowledge", name = "knowledge_chunks")
class DocumentChunk {

	@Id
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@Column(name = "organization_id", nullable = false, updatable = false)
	private UUID organizationId;

	@Column(name = "document_id", nullable = false, updatable = false)
	private UUID documentId;

	@Column(name = "chunk_index", nullable = false, updatable = false)
	private int chunkIndex;

	@Column(nullable = false, updatable = false)
	private String content;

	@Column(name = "page_number", updatable = false)
	private Integer pageNumber;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected DocumentChunk() {
		// For JPA.
	}

	/** Use {@link KnowledgeDocument#chunk}, which only allows it while indexing. */
	DocumentChunk(UUID organizationId, UUID documentId, int chunkIndex, String content, Integer pageNumber) {
		this.organizationId = Objects.requireNonNull(organizationId, "organizationId must not be null");
		this.documentId = Objects.requireNonNull(documentId, "documentId must not be null");
		if (chunkIndex < 0) {
			throw new IllegalArgumentException("chunkIndex must not be negative");
		}
		if (pageNumber != null && pageNumber < 1) {
			throw new IllegalArgumentException("pageNumber must be positive");
		}
		this.chunkIndex = chunkIndex;
		this.content = Objects.requireNonNull(content, "content must not be null");
		this.pageNumber = pageNumber;
	}

	UUID getId() {
		return id;
	}

	UUID getOrganizationId() {
		return organizationId;
	}

	UUID getDocumentId() {
		return documentId;
	}

	int getChunkIndex() {
		return chunkIndex;
	}

	String getContent() {
		return content;
	}

	Integer getPageNumber() {
		return pageNumber;
	}

	Instant getCreatedAt() {
		return createdAt;
	}
}
