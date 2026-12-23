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
 * <p>Without any excerpt the model is not asked: it would have nothing to answer with. No
 * transaction is open here; the model is called outside of one. Each question that got past the
 * authorization ends in exactly one record of {@link AssistantUsage}.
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
			usage.noEvidence(context);
			return new Answer(Outcome.NO_EVIDENCE, null, List.of());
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
		var cited = AssistantPrompts.citedNumbers(reply.text(), context.excerpts().size());
		usage.answered(context, reply, cited.size());
		var excerpts = context.excerpts();
		var sources = IntStream.range(0, excerpts.size())
			.mapToObj(i -> Source.of(i + 1, excerpts.get(i), cited.contains(i + 1)))
			.toList();
		return new Answer(Outcome.ANSWERED, reply.text(), sources);
	}

	/** How a question ended, when it got an answer. */
	enum Outcome {

		/** The model answered with the sources it was given. */
		ANSWERED,

		/** No authorized excerpt was found: the interface says so in its own words. */
		NO_EVIDENCE
	}

	/**
	 * The answer to a question.
	 *
	 * @param answer the model's text, with citations such as {@code [1]}; {@code null} without
	 *        evidence
	 * @param sources the excerpts sent to the model, numbered as the citations
	 */
	record Answer(Outcome outcome, String answer, List<Source> sources) {
	}

	/**
	 * An excerpt the answer was given, which the member may read: its number in the citations, its
	 * document and where it is, and whether the answer cites it.
	 *
	 * @param pageNumber the page of a PDF, or {@code null} for an article
	 */
	record Source(int number, UUID documentId, String documentTitle, KnowledgeSourceType sourceType,
			Integer pageNumber, String excerpt, boolean cited) {

		static Source of(int number, KnowledgeExcerpt excerpt, boolean cited) {
			return new Source(number, excerpt.documentId(), excerpt.documentTitle(), excerpt.sourceType(),
					excerpt.pageNumber(), excerpt.content(), cited);
		}
	}
}
