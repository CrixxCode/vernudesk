package com.vernudesk.assistant.internal;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import org.springframework.stereotype.Service;

import com.vernudesk.knowledge.KnowledgeExcerpt;
import com.vernudesk.knowledge.KnowledgeSourceType;

/**
 * Answers one question with the knowledge the member may read (VD-S4-04, VD-S4-05). The context
 * comes from {@link AssistantContexts}, which has already checked the member and retrieved only the
 * excerpts of their organization, published and visible to them: shared ones for a customer, shared
 * and internal ones for the staff. Only those excerpts go to the model, and only they come back as
 * sources. The newest turns of the conversation help the model understand a follow-up (VD-S5-12,
 * ADR-0014); since VD-S5-13 (ADR-0015) they are read from the saved conversation, never from the
 * browser, and each finished turn is saved in the member's conversation ({@link Conversations}).
 *
 * <p>The model is always asked, even without excerpts, so that it can reply to a greeting. An
 * answer is only presented as backed by the knowledge base when it is (VD-S4-06, VD-S5-12):
 * <ul>
 * <li>if the model says the excerpts do not answer ({@value Citations#NO_EVIDENCE}), or answers
 * without citing any excerpt it was given, the outcome is {@link Outcome#NO_EVIDENCE} and its text
 * is not shown: an uncited answer may be invented;</li>
 * <li>citations of numbers no excerpt has are removed, and the sources are exactly the excerpts
 * the answer cites, which the member may open and check;</li>
 * <li>a reply marked as conversation ({@link ConversationReply}) and without citations is shown as
 * {@link Outcome#CONVERSATION}, without sources, only if it is short; a longer one may carry
 * invented facts and ends as {@link Outcome#NO_EVIDENCE}.</li>
 * </ul>
 * No transaction is open here; the model is called outside of one. Each question that got past
 * the authorization ends in exactly one record of {@link AssistantUsage}. Errors, limits and
 * invalid questions are not saved.
 */
@Service
class AssistantAnswers {

	private final AssistantContexts contexts;
	private final AssistantModel model;
	private final AssistantUsage usage;
	private final Conversations conversations;

	AssistantAnswers(AssistantContexts contexts, AssistantModel model, AssistantUsage usage,
			Conversations conversations) {
		this.contexts = contexts;
		this.model = model;
		this.usage = usage;
		this.conversations = conversations;
	}

	/**
	 * @throws InvalidQuestionException if the question is blank or too long
	 * @throws com.vernudesk.organizations.OrganizationNotFoundException if the account is not an
	 *         active member of an active organization with that id
	 * @throws com.vernudesk.organizations.OrganizationAccessDeniedException without
	 *         {@code assistant:use}
	 * @throws AssistantLimitExceededException over one of the limits
	 * @throws AssistantUnavailableException without a model, if a provider fails, or if the model
	 *         answers nothing
	 */
	Answer ask(UUID organizationId, String question, AnswerLanguage language) {
		return ask(organizationId, question, language, null);
	}

	/**
	 * Asks in the member's conversation with that id, or in a new one without it, and saves the
	 * finished turn there.
	 *
	 * @throws ConversationNotFoundException if the conversation is not visible to the member
	 * @throws ConversationFullException if it already has {@value Conversations#MAX_TURNS} turns
	 * @see #ask(UUID, String, AnswerLanguage)
	 */
	Answer ask(UUID organizationId, String question, AnswerLanguage language, UUID conversationId) {
		var context = contexts.resolve(organizationId, question, conversationId);
		var reply = reply(context, language);
		var id = conversations.record(organizationId, conversationId, new ConversationStore.NewTurn(
				context.question(), reply.answer().answer(), reply.answer().outcome(), language, reply.sources()));
		return reply.answer().in(id);
	}

	private Reply reply(AssistantContext context, AnswerLanguage language) {
		AssistantModel.ModelReply reply;
		try {
			reply = model.reply(AssistantPrompts.instructions(language),
					AssistantPrompts.message(context.question(), context.excerpts(), context.history()));
		}
		catch (AssistantUnavailableException ex) {
			usage.unavailable(context, ex);
			throw ex;
		}
		if (reply.text().isBlank()) {
			usage.emptyAnswer(context, reply);
			throw new AssistantUnavailableException("The chat model answered without text");
		}
		if (Citations.saysNoEvidence(reply.text())) {
			usage.noEvidence(context, AssistantUsage.NoEvidence.MODEL_FOUND_NONE, reply);
			return Reply.noEvidence();
		}
		var chat = ConversationReply.textOf(reply.text());
		if (chat != null && !Citations.hasCitations(chat)) {
			if (!ConversationReply.fits(chat)) {
				usage.noEvidence(context, AssistantUsage.NoEvidence.CONVERSATION_REJECTED, reply);
				return Reply.noEvidence();
			}
			usage.conversation(context, reply);
			return new Reply(new Answer(Outcome.CONVERSATION, chat, List.of(), null), List.of());
		}
		var verified = Citations.verify(chat != null ? chat : reply.text(), context.excerpts().size());
		if (verified.cited().isEmpty()) {
			usage.noEvidence(context, AssistantUsage.NoEvidence.UNCITED, reply);
			return Reply.noEvidence();
		}
		usage.answered(context, reply, verified);
		var excerpts = context.excerpts();
		var cited = IntStream.rangeClosed(1, excerpts.size()).filter(number -> verified.cited().contains(number)).boxed()
			.toList();
		var sources = cited.stream().map(number -> Source.of(number, excerpts.get(number - 1))).toList();
		var references = cited.stream()
			.map(number -> new ConversationStore.SourceRef(number, excerpts.get(number - 1).documentId(),
					excerpts.get(number - 1).chunkId()))
			.toList();
		return new Reply(new Answer(Outcome.ANSWERED, verified.text(), sources, null), references);
	}

	/** An answer and where its sources are, to save them. */
	private record Reply(Answer answer, List<ConversationStore.SourceRef> sources) {

		static Reply noEvidence() {
			return new Reply(new Answer(Outcome.NO_EVIDENCE, null, List.of(), null), List.of());
		}
	}

	/** How a question ended, when it got an answer. */
	enum Outcome {

		/** The model answered with the sources it was given. */
		ANSWERED,

		/**
		 * The knowledge the member may read does not answer the question: the model said so, its
		 * answer cited none, or its reply without sources was too long. The interface says so in
		 * its own words.
		 */
		NO_EVIDENCE,

		/**
		 * A short reply that needs no source, such as to a greeting or thanks (VD-S5-12). It states
		 * no fact of the knowledge base, so it comes without sources.
		 */
		CONVERSATION
	}

	/**
	 * The answer to a question.
	 *
	 * @param answer the model's text, with citations such as {@code [1]} of its sources only;
	 *        {@code null} without evidence; without citations in a conversation reply
	 * @param sources the excerpts the answer cites, by number; empty without evidence and in a
	 *        conversation reply
	 * @param conversationId the conversation the turn was saved in, to send with the next question
	 */
	record Answer(Outcome outcome, String answer, List<Source> sources, UUID conversationId) {

		Answer in(UUID conversation) {
			return new Answer(outcome, answer, sources, conversation);
		}
	}

	/**
	 * An excerpt the answer cites, which the member may read: its number in the citations (the
	 * numbers of excerpts not cited are skipped), its document and where it is, and its text. In a
	 * saved conversation, a source the member may not read now, or whose passage changed, is not
	 * available and has only its number (VD-S5-13).
	 *
	 * @param available whether the rest is there; always for a new answer
	 * @param pageNumber the page of a PDF, or {@code null} for an article
	 */
	record Source(int number, boolean available, UUID documentId, String documentTitle,
			KnowledgeSourceType sourceType, Integer pageNumber, String excerpt) {

		static Source of(int number, KnowledgeExcerpt excerpt) {
			return new Source(number, true, excerpt.documentId(), excerpt.documentTitle(), excerpt.sourceType(),
					excerpt.pageNumber(), excerpt.content());
		}

		static Source unavailable(int number) {
			return new Source(number, false, null, null, null, null, null);
		}
	}
}
