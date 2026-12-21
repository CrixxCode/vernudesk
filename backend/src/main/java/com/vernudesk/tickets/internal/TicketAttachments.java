package com.vernudesk.tickets.internal;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
 * Upload, list and download the attachments of a ticket (VD-S2-05, ADR-0009, VD-043). Every
 * method checks access with {@link OrganizationAccess} first; queries still filter by the
 * organization explicitly.
 *
 * <p>Domain rules:
 * <ul>
 * <li>Every action requires reading the ticket first (ADR-0006 section 4, rule 1); otherwise the
 * ticket is not found.</li>
 * <li>An attachment without a comment belongs to the ticket and is public. One with a comment has
 * the comment's visibility, and only the comment's author attaches files to it.</li>
 * <li>Attachments of internal notes need {@code ticket_comments:internal} to be listed or
 * downloaded (rule 2); otherwise they do not exist for the member.</li>
 * <li>A closed ticket accepts files on internal notes only (VD-043, like VD-042).</li>
 * <li>Each request carries 1 to 5 files of the allowed types, at most 10 MB each. All of them are
 * validated before any is stored, so a request is accepted or refused as a whole.</li>
 * </ul>
 */
@Service
class TicketAttachments {

	static final int MAX_FILES_PER_REQUEST = 5;

	private final OrganizationAccess access;
	private final OrganizationMemberships memberships;
	private final TicketRepository tickets;
	private final TicketCommentRepository comments;
	private final TicketAttachmentRepository attachments;
	private final ObjectStorage storage;

	TicketAttachments(OrganizationAccess access, OrganizationMemberships memberships, TicketRepository tickets,
			TicketCommentRepository comments, TicketAttachmentRepository attachments, ObjectStorage storage) {
		this.access = access;
		this.memberships = memberships;
		this.tickets = tickets;
		this.comments = comments;
		this.attachments = attachments;
		this.storage = storage;
	}

	/** Attaches the files to the ticket, or to the member's own comment when one is given. */
	@Transactional
	public List<AttachmentDetails> upload(UUID organizationId, UUID ticketId, UUID commentId, List<MultipartFile> files) {
		var member = access.require(organizationId, OrganizationPermission.TICKET_ATTACHMENTS_UPLOAD);
		if (files == null || files.isEmpty() || files.size() > MAX_FILES_PER_REQUEST) {
			throw TicketProblems.invalidFileCount();
		}
		// Shared lock, as for comments: a public file cannot slip in while the ticket closes.
		var ticket = tickets.findForShareByOrganizationIdAndId(organizationId, ticketId)
			.filter(candidate -> Tickets.canRead(member, candidate))
			.orElseThrow(TicketProblems::ticketNotFound);
		var visibility = CommentVisibility.PUBLIC;
		if (commentId != null) {
			visibility = comments.findByOrganizationIdAndTicketIdAndId(organizationId, ticketId, commentId)
				.filter(comment -> comment.getAuthorMembershipId().equals(member.membershipId()))
				.map(TicketComment::getVisibility)
				.orElseThrow(TicketProblems::commentNotFound);
		}
		ticket.requireAcceptsAttachment(visibility);

		var validated = new ArrayList<AttachmentFile>();
		for (var file : files) {
			if (file.getSize() > AttachmentFile.MAX_SIZE_BYTES) {
				throw TicketProblems.fileTooLarge(); // before reading it into memory
			}
			validated.add(AttachmentFile.of(file.getOriginalFilename(), bytesOf(file)));
		}

		var uploaderName = memberships.displayNames(organizationId, List.of(member.membershipId()))
			.get(member.membershipId());
		var details = new ArrayList<AttachmentDetails>();
		for (var file : validated) {
			var key = storage.newKey(organizationId);
			storage.put(key, file.content()); // deleted again if the transaction rolls back
			var attachment = attachments.saveAndFlush(new TicketAttachment(organizationId, ticketId, commentId,
					member.membershipId(), key, file));
			details.add(detailsOf(attachment, visibility, uploaderName));
		}
		return details;
	}

	/** Oldest first; without the attachments of internal notes unless the member reads them. */
	@Transactional(readOnly = true)
	public List<AttachmentDetails> list(UUID organizationId, UUID ticketId) {
		var member = access.requireAny(organizationId, OrganizationPermission.TICKETS_READ_ALL,
				OrganizationPermission.TICKETS_READ_OWN);
		readableTicket(member, ticketId);
		var visibleComments = visibleCommentVisibilities(member, ticketId);
		var visible = attachments.findByOrganizationIdAndTicketIdOrderByCreatedAt(organizationId, ticketId)
			.stream()
			.filter(attachment -> attachment.getCommentId() == null
					|| visibleComments.containsKey(attachment.getCommentId()))
			.toList();
		var names = memberships.displayNames(organizationId,
				visible.stream().map(TicketAttachment::getUploaderMembershipId).toList());
		return visible.stream()
			.map(attachment -> detailsOf(attachment, attachment.getCommentId() == null ? CommentVisibility.PUBLIC
					: visibleComments.get(attachment.getCommentId()), names.get(attachment.getUploaderMembershipId())))
			.toList();
	}

	/** The file, after checking {@code ticket_attachments:download} and access to the attachment. */
	@Transactional(readOnly = true)
	public AttachmentContent download(UUID organizationId, UUID ticketId, UUID attachmentId) {
		var member = access.require(organizationId, OrganizationPermission.TICKET_ATTACHMENTS_DOWNLOAD);
		readableTicket(member, ticketId);
		var attachment = attachments.findByOrganizationIdAndTicketIdAndId(organizationId, ticketId, attachmentId)
			.filter(candidate -> canRead(member, candidate))
			.orElseThrow(TicketProblems::attachmentNotFound);
		return new AttachmentContent(attachment.getOriginalFilename(), attachment.getContentType(),
				attachment.getSizeBytes(), storage.open(attachment.getStorageKey()));
	}

	private Ticket readableTicket(OrganizationMember member, UUID ticketId) {
		return tickets.findByOrganizationIdAndId(member.organizationId(), ticketId)
			.filter(ticket -> Tickets.canRead(member, ticket))
			.orElseThrow(TicketProblems::ticketNotFound);
	}

	private boolean canRead(OrganizationMember member, TicketAttachment attachment) {
		if (attachment.getCommentId() == null || member.has(OrganizationPermission.TICKET_COMMENTS_INTERNAL)) {
			return true;
		}
		return comments
			.findByOrganizationIdAndTicketIdAndId(attachment.getOrganizationId(), attachment.getTicketId(),
					attachment.getCommentId())
			.filter(comment -> comment.getVisibility() == CommentVisibility.PUBLIC)
			.isPresent();
	}

	/** The comments the member may read, by id: all with {@code ticket_comments:internal}, else public ones. */
	private Map<UUID, CommentVisibility> visibleCommentVisibilities(OrganizationMember member, UUID ticketId) {
		var visible = member.has(OrganizationPermission.TICKET_COMMENTS_INTERNAL)
				? comments.findByOrganizationIdAndTicketIdOrderByCreatedAt(member.organizationId(), ticketId)
				: comments.findByOrganizationIdAndTicketIdAndVisibilityOrderByCreatedAt(member.organizationId(),
						ticketId, CommentVisibility.PUBLIC);
		var byId = new HashMap<UUID, CommentVisibility>();
		visible.forEach(comment -> byId.put(comment.getId(), comment.getVisibility()));
		return byId;
	}

	private static byte[] bytesOf(MultipartFile file) {
		try {
			return file.getBytes();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private static AttachmentDetails detailsOf(TicketAttachment attachment, CommentVisibility visibility,
			String uploaderName) {
		return new AttachmentDetails(attachment.getId(), attachment.getTicketId(), attachment.getCommentId(),
				attachment.getUploaderMembershipId(), uploaderName, attachment.getOriginalFilename(),
				attachment.getContentType(), attachment.getSizeBytes(), visibility, attachment.getCreatedAt());
	}

	/** An attachment as the API returns it: never its storage key. */
	record AttachmentDetails(UUID id, UUID ticketId, UUID commentId, UUID uploaderMembershipId, String uploaderName,
			String filename, String contentType, long sizeBytes, CommentVisibility visibility, Instant createdAt) {
	}

	/** A file ready to be sent; the caller closes the stream. */
	record AttachmentContent(String filename, String contentType, long sizeBytes, InputStream content) {
	}
}
