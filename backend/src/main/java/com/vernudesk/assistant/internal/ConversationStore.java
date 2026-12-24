package com.vernudesk.assistant.internal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.vernudesk.assistant.internal.AssistantAnswers.Outcome;
import com.vernudesk.assistant.internal.AssistantContext.Audience;

/**
 * The saved conversations, {@code assistant.conversations} and {@code assistant.conversation_turns}
 * (V11, ADR-0015). Plain SQL in the caller's transaction, where the organization is already bound
 * and the member already checked: both tables have row-level security by organization, and every
 * query also filters by organization and membership, so that a member never reaches another
 * member's conversations. The rules (who sees what, the limits) are in {@link Conversations}.
 *
 * <p>Every read skips the conversations whose last message is older than
 * {@value Conversations#RETENTION_DAYS} days, whether or not they have been purged yet.
 */
@Component
class ConversationStore {

	private static final String NOT_EXPIRED = "last_message_at > now() - make_interval(days => "
			+ Conversations.RETENTION_DAYS + ")";

	/** Staff conversations are only visible to a reader who is staff now (ADR-0015 section 3). */
	private static final String VISIBLE = "(? OR audience = 'CUSTOMER')";

	private final JdbcTemplate jdbcTemplate;

	ConversationStore(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	/**
	 * The member's conversation with that id, if it is visible to them and has not expired.
	 *
	 * @param staff whether the reader is staff now, and so also sees staff conversations
	 * @param lock whether to lock the row until the end of the transaction, to add a turn
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public Optional<Conversation> find(UUID organizationId, UUID membershipId, UUID conversationId, boolean staff,
			boolean lock) {
		return jdbcTemplate.query("""
				SELECT id, audience, title, turn_count, created_at, last_message_at
				FROM assistant.conversations
				WHERE organization_id = ? AND membership_id = ? AND id = ? AND %s AND %s
				%s""".formatted(VISIBLE, NOT_EXPIRED, lock ? "FOR UPDATE" : ""), ConversationStore::conversation,
				organizationId, membershipId, conversationId, staff)
			.stream()
			.findFirst();
	}

	/** The member's visible conversations that have not expired, the latest message first. */
	@Transactional(propagation = Propagation.MANDATORY)
	public List<Conversation> list(UUID organizationId, UUID membershipId, boolean staff, int limit) {
		return jdbcTemplate.query("""
				SELECT id, audience, title, turn_count, created_at, last_message_at
				FROM assistant.conversations
				WHERE organization_id = ? AND membership_id = ? AND %s AND %s
				ORDER BY last_message_at DESC, id DESC
				LIMIT ?""".formatted(VISIBLE, NOT_EXPIRED), ConversationStore::conversation, organizationId,
				membershipId, staff, limit);
	}

	/** Creates an empty conversation and returns its id. */
	@Transactional(propagation = Propagation.MANDATORY)
	public UUID create(UUID organizationId, UUID membershipId, Audience audience, String title) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO assistant.conversations (organization_id, membership_id, audience, title)
				VALUES (?, ?, ?, ?)
				RETURNING id""", UUID.class, organizationId, membershipId, audience.name(), title);
	}

	/**
	 * Deletes the member's conversations beyond the {@code keep} with the latest messages, whatever
	 * their audience and even if expired, and returns how many.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public int keepLatest(UUID organizationId, UUID membershipId, int keep) {
		return jdbcTemplate.update("""
				DELETE FROM assistant.conversations
				WHERE organization_id = ? AND id IN (
				    SELECT id FROM assistant.conversations
				    WHERE organization_id = ? AND membership_id = ?
				    ORDER BY last_message_at DESC, id DESC
				    OFFSET ?)""", organizationId, organizationId, membershipId, keep);
	}

	/**
	 * Adds a turn at that position and moves the conversation's last message to now. The
	 * conversation must be locked or just created in this transaction.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void append(UUID organizationId, UUID conversationId, int position, NewTurn turn) {
		jdbcTemplate.update("""
				INSERT INTO assistant.conversation_turns
				    (organization_id, conversation_id, position, question, answer, outcome, language, sources)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb)""", organizationId, conversationId, position, turn.question(),
				turn.answer(), turn.outcome().name(), turn.language().code(), sourcesJson(turn.sources()));
		jdbcTemplate.update("""
				UPDATE assistant.conversations
				SET turn_count = ?, last_message_at = greatest(now(), created_at)
				WHERE organization_id = ? AND id = ?""", position, organizationId, conversationId);
	}

	/** The turns of a conversation, oldest first; the newest {@code limit} if it is not null. */
	@Transactional(propagation = Propagation.MANDATORY)
	public List<StoredTurn> turns(UUID organizationId, UUID conversationId, Integer limit) {
		var sources = new LinkedHashMap<Integer, List<SourceRef>>();
		jdbcTemplate.query("""
				SELECT t.position, s.number, s.document_id, s.chunk_id
				FROM assistant.conversation_turns t
				CROSS JOIN LATERAL jsonb_to_recordset(t.sources) AS s(number integer, document_id uuid, chunk_id uuid)
				WHERE t.organization_id = ? AND t.conversation_id = ?
				ORDER BY t.position, s.number""", row -> {
			sources.computeIfAbsent(row.getInt("position"), position -> new ArrayList<>())
				.add(new SourceRef(row.getInt("number"), row.getObject("document_id", UUID.class),
						row.getObject("chunk_id", UUID.class)));
		}, organizationId, conversationId);
		var turns = new ArrayList<>(jdbcTemplate.query("""
				SELECT position, question, answer, outcome, created_at
				FROM assistant.conversation_turns
				WHERE organization_id = ? AND conversation_id = ?
				ORDER BY position DESC
				LIMIT ?""", (row, number) -> turn(row, sources), organizationId, conversationId,
				limit == null ? Conversations.MAX_TURNS : limit));
		return turns.reversed();
	}

	/** Deletes the member's conversation if it is visible to them; whether it did. */
	@Transactional(propagation = Propagation.MANDATORY)
	public boolean delete(UUID organizationId, UUID membershipId, UUID conversationId, boolean staff) {
		return jdbcTemplate.update("""
				DELETE FROM assistant.conversations
				WHERE organization_id = ? AND membership_id = ? AND id = ? AND %s AND %s"""
			.formatted(VISIBLE, NOT_EXPIRED), organizationId, membershipId, conversationId, staff) == 1;
	}

	/**
	 * Deletes all the member's conversations in this organization, also those hidden from them
	 * (another audience, expired), and returns how many.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public int deleteAll(UUID organizationId, UUID membershipId) {
		return jdbcTemplate.update("DELETE FROM assistant.conversations WHERE organization_id = ? AND membership_id = ?",
				organizationId, membershipId);
	}

	/** Deletes the organization's expired conversations, of every member, and returns how many. */
	@Transactional(propagation = Propagation.MANDATORY)
	public int purge(UUID organizationId) {
		return jdbcTemplate.update("""
				DELETE FROM assistant.conversations
				WHERE organization_id = ? AND NOT (%s)""".formatted(NOT_EXPIRED), organizationId);
	}

	/**
	 * The references as JSON, written here because they hold only numbers and ids: never a title or
	 * a passage, which are read again from the library when the conversation is opened.
	 */
	static String sourcesJson(List<SourceRef> sources) {
		var json = new StringBuilder("[");
		for (var source : sources) {
			if (json.length() > 1) {
				json.append(',');
			}
			json.append("{\"number\":")
				.append(source.number())
				.append(",\"document_id\":\"")
				.append(source.documentId())
				.append("\",\"chunk_id\":\"")
				.append(source.chunkId())
				.append("\"}");
		}
		return json.append(']').toString();
	}

	private static Conversation conversation(ResultSet row, int number) throws SQLException {
		return new Conversation(row.getObject("id", UUID.class), Audience.valueOf(row.getString("audience")),
				row.getString("title"), row.getInt("turn_count"), instant(row, "created_at"),
				instant(row, "last_message_at"));
	}

	private static StoredTurn turn(ResultSet row, Map<Integer, List<SourceRef>> sources) throws SQLException {
		var position = row.getInt("position");
		return new StoredTurn(position, row.getString("question"), row.getString("answer"),
				Outcome.valueOf(row.getString("outcome")), instant(row, "created_at"),
				List.copyOf(sources.getOrDefault(position, List.of())));
	}

	private static Instant instant(ResultSet row, String column) throws SQLException {
		return row.getObject(column, OffsetDateTime.class).toInstant();
	}

	/** A conversation as stored; {@code turnCount} is also the position of its last turn. */
	record Conversation(UUID id, Audience audience, String title, int turnCount, Instant createdAt,
			Instant lastMessageAt) {
	}

	/**
	 * A finished turn to keep.
	 *
	 * @param answer the text shown, with its citations; {@code null} without evidence
	 * @param sources the cited excerpts, only for an answer
	 */
	record NewTurn(String question, String answer, Outcome outcome, AnswerLanguage language, List<SourceRef> sources) {

		NewTurn {
			sources = List.copyOf(sources);
		}
	}

	/** A turn as stored. */
	record StoredTurn(int position, String question, String answer, Outcome outcome, Instant createdAt,
			List<SourceRef> sources) {
	}

	/** Where a cited excerpt was: its number in the answer, its document and its chunk. */
	record SourceRef(int number, UUID documentId, UUID chunkId) {
	}
}
