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
 * sources. One question, one answer, no history (ADR-0013 section 2), and nothing is stored.
 *
 * <p>An answer is only presented as backed by the knowledge base when it is (VD-S4-06):
 * <ul>
 * <li>without any excerpt close enough to the question, the model is not asked;</li>
 * <li>if the model says the excerpts do not answer ({@value Citations#NO_EVIDENCE}), or answers
 * without citing any excerpt it was given, the outcome is {@link Outcome#NO_EVIDENCE} and its text
 * is not shown: an uncited answer may be invented;</li>
 * <li>citations of numbers no excerpt has are removed, and the sources are exactly the excerpts
 * the answer cites, which the member may open and check.</li>
 * </ul>
 * No transaction is open here; the model is called outside of one. Each question that got past
 * the authorization ends in exactly one record of {@link AssistantUsage}.
 */
@Service
class AssistantAnswers {

	private final AssistantContexts contexts;
	private final AssistantModel model;
	private final AssistantUsage usage;

	AssistantAnswers(AssistantContexts contexts, AssistantModel model, AssistantUsage usage) {
		this.contexts = contexts;
		this.model = model;
		this.usage = usage;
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
		var context = contexts.resolve(organizationId, question);
		if (context.excerpts().isEmpty()) {
			usage.noEvidence(context, AssistantUsage.NoEvidence.NO_EXCERPTS, null);
			return Answer.noEvidence();
		}
		AssistantModel.ModelReply reply;
		try {
			reply = model.reply(AssistantPrompts.instructions(language),
					AssistantPrompts.message(context.question(), context.excerpts()));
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
			return Answer.noEvidence();
		}
		var verified = Citations.verify(reply.text(), context.excerpts().size());
		if (verified.cited().isEmpty()) {
			usage.noEvidence(context, AssistantUsage.NoEvidence.UNCITED, reply);
			return Answer.noEvidence();
		}
		usage.answered(context, reply, verified);
		var excerpts = context.excerpts();
		var sources = IntStream.rangeClosed(1, excerpts.size())
			.filter(number -> verified.cited().contains(number))
			.mapToObj(number -> Source.of(number, excerpts.get(number - 1)))
			.toList();
		return new Answer(Outcome.ANSWERED, verified.text(), sources);
	}

	/** How a question ended, when it got an answer. */
	enum Outcome {

		/** The model answered with the sources it was given. */
		ANSWERED,

		/**
		 * The knowledge the member may read does not answer the question: no excerpt was close
		 * enough, the model said so, or its answer cited none. The interface says so in its own
		 * words.
		 */
		NO_EVIDENCE
	}

	/**
	 * The answer to a question.
	 *
	 * @param answer the model's text, with citations such as {@code [1]} of its sources only;
	 *        {@code null} without evidence
	 * @param sources the excerpts the answer cites, by number; empty without evidence
	 */
	record Answer(Outcome outcome, String answer, List<Source> sources) {

		static Answer noEvidence() {
			return new Answer(Outcome.NO_EVIDENCE, null, List.of());
		}
	}

	/**
	 * An excerpt the answer cites, which the member may read: its number in the citations (the
	 * numbers of excerpts not cited are skipped), its document and where it is, and its text.
	 *
	 * @param pageNumber the page of a PDF, or {@code null} for an article
	 */
	record Source(int number, UUID documentId, String documentTitle, KnowledgeSourceType sourceType,
			Integer pageNumber, String excerpt) {

		static Source of(int number, KnowledgeExcerpt excerpt) {
			return new Source(number, excerpt.documentId(), excerpt.documentTitle(), excerpt.sourceType(),
					excerpt.pageNumber(), excerpt.content());
		}
	}
}
