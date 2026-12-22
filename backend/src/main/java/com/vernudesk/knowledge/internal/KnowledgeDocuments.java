package com.vernudesk.knowledge.internal;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.vernudesk.organizations.OrganizationAccess;
import com.vernudesk.organizations.OrganizationMember;
import com.vernudesk.organizations.OrganizationMemberships;
import com.vernudesk.organizations.OrganizationPermission;
import com.vernudesk.storage.ObjectStorage;

/**
 * The knowledge base of an organization: managing it (VD-S3-02) and reading it (VD-S3-03). Every
 * method checks access with {@link OrganizationAccess} first, which binds the organization's RLS
 * context; queries still filter by the organization.
 *
 * <p>Who reads what (ADR-0006, VD-015):
 * <ul>
 * <li>{@code knowledge:manage} (owners and administrators) reads the whole library, drafts
 * included, with the management data: indexing status and creator.</li>
 * <li>{@code knowledge:read_internal} (staff) reads published documents of any visibility.</li>
 * <li>{@code knowledge:read_shared} (everyone, customers included) reads published documents
 * shared with customers.</li>
 * <li>A document the member may not read is answered as not found, like one that does not exist,
 * so its id reveals nothing. Lists are filtered in the database, never after loading.</li>
 * </ul>
 *
 * <p>Rules for changes, all with {@code knowledge:manage}:
 * <ul>
 * <li>A new document is an internal draft unless the request says otherwise, and waits to be
 * indexed.</li>
 * <li>Only a change of title, text or file sends it back to be indexed, and deletes its chunks
 * and their vectors in the same transaction: no chunk of an older content is ever left to be
 * found, even if indexing it again fails (VD-S3-06, VD-048). Visibility and publication never
 * do: a draft keeps its chunks, which {@link ChunkSearch} only returns while it is published.
 * Sending the values it already has changes nothing.</li>
 * <li>Asking to index it again without changing it keeps its chunks, which still match its
 * content, until the new run replaces them.</li>
 * <li>A PDF's file is stored before its row is written and deleted again if the transaction rolls
 * back. A replaced or deleted file is removed from storage only once the transaction commits.</li>
 * <li>Changes lock the document's row, so two requests on the same document apply one after the
 * other.</li>
 * <li>Whenever a document waits to be indexed, a job for its current generation is queued in the
 * same transaction (ADR-0010); the background indexer does the rest.</li>
 * </ul>
 */
@Service
class KnowledgeDocuments {

	static final int MAX_TITLE_LENGTH = 200;
	static final int MAX_BODY_LENGTH = 100_000;

	private final OrganizationAccess access;
	private final OrganizationMemberships memberships;
	private final KnowledgeDocumentRepository documents;
	private final ObjectStorage storage;
	private final IndexingQueue indexingQueue;
	private final DocumentChunkRepository chunks;

	KnowledgeDocuments(OrganizationAccess access, OrganizationMemberships memberships,
			KnowledgeDocumentRepository documents, ObjectStorage storage, IndexingQueue indexingQueue,
			DocumentChunkRepository chunks) {
		this.access = access;
		this.memberships = memberships;
		this.documents = documents;
		this.storage = storage;
		this.indexingQueue = indexingQueue;
		this.chunks = chunks;
	}

	@Transactional
	public DocumentDetails createArticle(UUID organizationId, String title, String body, DocumentVisibility visibility) {
		var member = access.require(organizationId, OrganizationPermission.KNOWLEDGE_MANAGE);
		var document = documents.saveAndFlush(KnowledgeDocument.article(organizationId, member.membershipId(),
				validTitle(title), validBody(DocumentType.ARTICLE, body), visibilityOrDefault(visibility)));
		queueIndexing(document);
		return detailsOf(document);
	}

	/** Without a title, the document takes the file's name without its extension. */
	@Transactional
	public DocumentDetails uploadPdf(UUID organizationId, MultipartFile file, String title,
			DocumentVisibility visibility) {
		var member = access.require(organizationId, OrganizationPermission.KNOWLEDGE_MANAGE);
		var upload = pdfOf(file);
		var documentTitle = title == null ? titleFrom(upload.filename()) : validTitle(title);
		var key = storage.newKey(organizationId);
		storage.put(key, upload.content()); // deleted again if the transaction rolls back
		var document = documents.saveAndFlush(KnowledgeDocument.pdf(organizationId, member.membershipId(),
				documentTitle, upload.storedAs(key), visibilityOrDefault(visibility)));
		queueIndexing(document);
		return detailsOf(document);
	}

	/** The documents the member may read, most recently changed first, without the texts. */
	@Transactional(readOnly = true)
	public List<DocumentSummary> list(UUID organizationId) {
		var member = requireRead(organizationId);
		if (!member.has(OrganizationPermission.KNOWLEDGE_MANAGE)) {
			var readable = member.has(OrganizationPermission.KNOWLEDGE_READ_INTERNAL)
					? documents.findByOrganizationIdAndPublicationStatusOrderByUpdatedAtDesc(organizationId,
							PublicationStatus.PUBLISHED)
					: documents.findByOrganizationIdAndPublicationStatusAndVisibilityOrderByUpdatedAtDesc(
							organizationId, PublicationStatus.PUBLISHED, DocumentVisibility.SHARED_WITH_CUSTOMERS);
			return readable.stream().map(KnowledgeDocuments::publishedSummaryOf).toList();
		}
		var library = documents.findByOrganizationIdOrderByUpdatedAtDesc(organizationId);
		var names = memberships.displayNames(organizationId,
				library.stream().map(KnowledgeDocument::getCreatedByMembershipId).toList());
		return library.stream().map(document -> summaryOf(document, names.get(document.getCreatedByMembershipId())))
			.toList();
	}

	@Transactional(readOnly = true)
	public DocumentDetails read(UUID organizationId, UUID documentId) {
		var member = requireRead(organizationId);
		var document = readable(member, documentId);
		return member.has(OrganizationPermission.KNOWLEDGE_MANAGE) ? detailsOf(document) : publishedDetailsOf(document);
	}

	/**
	 * Sets the title, the text (articles only), the visibility and the publication. A PDF's file is
	 * replaced with {@link #replaceFile}.
	 */
	@Transactional
	public DocumentDetails update(UUID organizationId, UUID documentId, String title, String body,
			DocumentVisibility visibility, PublicationStatus publication) {
		Objects.requireNonNull(visibility, "visibility must not be null");
		Objects.requireNonNull(publication, "publication must not be null");
		access.require(organizationId, OrganizationPermission.KNOWLEDGE_MANAGE);
		var document = locked(organizationId, documentId);
		var generation = document.getIndexingGeneration();
		var newTitle = validTitle(title);
		if (document.getType() == DocumentType.ARTICLE) {
			var newBody = validBody(DocumentType.ARTICLE, body);
			if (!newTitle.equals(document.getTitle()) || !newBody.equals(document.getBody())) {
				document.editArticle(newTitle, newBody);
			}
		}
		else {
			if (body != null) {
				throw KnowledgeProblems.invalidBody(DocumentType.PDF);
			}
			if (!newTitle.equals(document.getTitle())) {
				document.retitle(newTitle);
			}
		}
		if (visibility != document.getVisibility()) {
			document.changeVisibility(visibility);
		}
		if (publication != document.getPublicationStatus()) {
			if (publication == PublicationStatus.PUBLISHED) {
				document.publish();
			}
			else {
				document.unpublish();
			}
		}
		var saved = documents.saveAndFlush(document);
		if (saved.getIndexingGeneration() != generation) {
			contentChanged(saved);
		}
		return detailsOf(saved);
	}

	/**
	 * Indexes the document again from the start, for example after a failure: a new generation,
	 * so that a run in progress discards its result. Its content did not change, so its chunks
	 * stay until the new run replaces them.
	 */
	@Transactional
	public DocumentDetails reindex(UUID organizationId, UUID documentId) {
		access.require(organizationId, OrganizationPermission.KNOWLEDGE_MANAGE);
		var document = locked(organizationId, documentId);
		document.requestIndexing();
		var saved = documents.saveAndFlush(document);
		queueIndexing(saved);
		return detailsOf(saved);
	}

	/** A new file for a PDF document, which keeps its id, visibility and publication. */
	@Transactional
	public DocumentDetails replaceFile(UUID organizationId, UUID documentId, MultipartFile file) {
		access.require(organizationId, OrganizationPermission.KNOWLEDGE_MANAGE);
		var document = locked(organizationId, documentId);
		if (document.getType() != DocumentType.PDF) {
			throw KnowledgeProblems.notAPdf();
		}
		var upload = pdfOf(file);
		var previousKey = document.getStorageKey();
		var key = storage.newKey(organizationId);
		storage.put(key, upload.content());
		document.replaceFile(upload.storedAs(key));
		var saved = documents.saveAndFlush(document);
		contentChanged(saved);
		storage.delete(previousKey); // once the transaction commits
		return detailsOf(saved);
	}

	/** The file of a PDF document the member may read; the caller closes the stream. */
	@Transactional(readOnly = true)
	public DocumentFile download(UUID organizationId, UUID documentId) {
		var document = readable(requireRead(organizationId), documentId);
		if (document.getType() != DocumentType.PDF) {
			throw KnowledgeProblems.notAPdf();
		}
		return new DocumentFile(document.getOriginalFilename(), document.getContentType(), document.getSizeBytes(),
				storage.open(document.getStorageKey()));
	}

	/** Deletes the document for good, with its chunks, their vectors and, once committed, its file. */
	@Transactional
	public void delete(UUID organizationId, UUID documentId) {
		access.require(organizationId, OrganizationPermission.KNOWLEDGE_MANAGE);
		var document = locked(organizationId, documentId);
		documents.delete(document);
		documents.flush(); // the chunks go with it (ON DELETE CASCADE)
		if (document.getStorageKey() != null) {
			storage.delete(document.getStorageKey());
		}
	}

	private OrganizationMember requireRead(UUID organizationId) {
		return access.requireAny(organizationId, OrganizationPermission.KNOWLEDGE_MANAGE,
				OrganizationPermission.KNOWLEDGE_READ_INTERNAL, OrganizationPermission.KNOWLEDGE_READ_SHARED);
	}

	private KnowledgeDocument readable(OrganizationMember member, UUID documentId) {
		return documents.findByOrganizationIdAndId(member.organizationId(), documentId)
			.filter(document -> canRead(member, document))
			.orElseThrow(KnowledgeProblems::documentNotFound);
	}

	/** The rule of the class comment, for one document. */
	static boolean canRead(OrganizationMember member, KnowledgeDocument document) {
		if (member.has(OrganizationPermission.KNOWLEDGE_MANAGE)) {
			return true;
		}
		if (document.getPublicationStatus() != PublicationStatus.PUBLISHED) {
			return false;
		}
		return member.has(OrganizationPermission.KNOWLEDGE_READ_INTERNAL)
				|| (member.has(OrganizationPermission.KNOWLEDGE_READ_SHARED) && document.isReadableByCustomers());
	}

	/**
	 * After a change of title, text or file: the chunks of the old content go now, with their
	 * vectors, and the new content is queued. A run that started before the change cannot store
	 * its result (ADR-0010); one that stored it just before waits for this row's lock and has its
	 * chunks deleted here.
	 */
	private void contentChanged(KnowledgeDocument document) {
		chunks.deleteByOrganizationIdAndDocumentId(document.getOrganizationId(), document.getId());
		queueIndexing(document);
	}

	private void queueIndexing(KnowledgeDocument document) {
		indexingQueue.schedule(document.getOrganizationId(), document.getId(), document.getIndexingGeneration());
	}

	private KnowledgeDocument locked(UUID organizationId, UUID documentId) {
		return documents.findForUpdateByOrganizationIdAndId(organizationId, documentId)
			.orElseThrow(KnowledgeProblems::documentNotFound);
	}

	private static PdfUpload pdfOf(MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw KnowledgeProblems.invalidPdf();
		}
		if (file.getSize() > PdfUpload.MAX_SIZE_BYTES) {
			throw KnowledgeProblems.pdfTooLarge(); // before reading it into memory
		}
		try {
			return PdfUpload.of(file.getOriginalFilename(), file.getBytes());
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private static String validTitle(String title) {
		var stripped = title == null ? "" : title.strip();
		if (stripped.isEmpty() || stripped.length() > MAX_TITLE_LENGTH) {
			throw KnowledgeProblems.invalidTitle();
		}
		return stripped;
	}

	private static String validBody(DocumentType type, String body) {
		var stripped = body == null ? "" : body.strip();
		if (stripped.isEmpty() || stripped.length() > MAX_BODY_LENGTH) {
			throw KnowledgeProblems.invalidBody(type);
		}
		return stripped;
	}

	/** {@code Billing guide.pdf} becomes {@code Billing guide}, shortened to fit a title. */
	static String titleFrom(String filename) {
		var name = filename.substring(0, filename.length() - ".pdf".length()).strip();
		if (name.isEmpty()) {
			name = filename;
		}
		return name.length() > MAX_TITLE_LENGTH ? name.substring(0, MAX_TITLE_LENGTH).strip() : name;
	}

	private static DocumentVisibility visibilityOrDefault(DocumentVisibility visibility) {
		return visibility == null ? DocumentVisibility.INTERNAL : visibility;
	}

	private DocumentDetails detailsOf(KnowledgeDocument document) {
		var creator = document.getCreatedByMembershipId();
		var name = memberships.displayNames(document.getOrganizationId(), List.of(creator)).get(creator);
		return new DocumentDetails(document.getId(), document.getType(), document.getTitle(), document.getBody(),
				fileOf(document), document.getVisibility(), document.getPublicationStatus(),
				document.getIndexingStatus(), document.getIndexingError(), document.getIndexedAt(), creator, name,
				document.getCreatedAt(), document.getUpdatedAt());
	}

	/** For readers without {@code knowledge:manage}: no indexing data and no creator. */
	private static DocumentDetails publishedDetailsOf(KnowledgeDocument document) {
		return new DocumentDetails(document.getId(), document.getType(), document.getTitle(), document.getBody(),
				fileOf(document), document.getVisibility(), document.getPublicationStatus(), null, null, null, null,
				null, document.getCreatedAt(), document.getUpdatedAt());
	}

	private static DocumentSummary publishedSummaryOf(KnowledgeDocument document) {
		return new DocumentSummary(document.getId(), document.getType(), document.getTitle(), fileOf(document),
				document.getVisibility(), document.getPublicationStatus(), null, null, null, document.getCreatedAt(),
				document.getUpdatedAt());
	}

	private static DocumentSummary summaryOf(KnowledgeDocument document, String creatorName) {
		return new DocumentSummary(document.getId(), document.getType(), document.getTitle(), fileOf(document),
				document.getVisibility(), document.getPublicationStatus(), document.getIndexingStatus(),
				document.getCreatedByMembershipId(), creatorName, document.getCreatedAt(), document.getUpdatedAt());
	}

	private static FileDetails fileOf(KnowledgeDocument document) {
		return document.getType() == DocumentType.PDF
				? new FileDetails(document.getOriginalFilename(), document.getContentType(), document.getSizeBytes())
				: null;
	}

	/**
	 * A document as the API returns it: never its storage key or hash. The indexing data and the
	 * creator are only filled in for {@code knowledge:manage}.
	 */
	record DocumentDetails(UUID id, DocumentType type, String title, String body, FileDetails file,
			DocumentVisibility visibility, PublicationStatus publicationStatus, IndexingStatus indexingStatus,
			String indexingError, Instant indexedAt, UUID createdByMembershipId, String createdByName,
			Instant createdAt, Instant updatedAt) {
	}

	/** A document in the library list, without its text. */
	record DocumentSummary(UUID id, DocumentType type, String title, FileDetails file, DocumentVisibility visibility,
			PublicationStatus publicationStatus, IndexingStatus indexingStatus, UUID createdByMembershipId,
			String createdByName, Instant createdAt, Instant updatedAt) {
	}

	/** The file of a PDF document; {@code null} for an article. */
	record FileDetails(String filename, String contentType, long sizeBytes) {
	}

	/** A file ready to be sent; the caller closes the stream. */
	record DocumentFile(String filename, String contentType, long sizeBytes, InputStream content) {
	}
}
