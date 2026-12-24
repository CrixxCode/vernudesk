package com.vernudesk.assistant.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.vernudesk.assistant.internal.AssistantAnswers.Answer;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * The assistant of one organization (VD-S4-04, VD-S4-05): a member asks a question and gets an
 * answer built only from the knowledge they may read, with its sources. The organization comes
 * from the path and is always checked on the server; the role, and with it which documents are
 * searched, comes from the member's membership, never from the request. The assistant only
 * answers: it changes nothing but the member's own saved conversations (VD-S5-13, ADR-0015), which
 * only that membership can list, open or delete; anything else answers 404.
 */
@RestController
@RequestMapping("/api/organizations/{organizationId}/assistant")
@Tag(name = "Assistant")
class AssistantController {

	private final AssistantAnswers answers;
	private final Conversations conversations;

	AssistantController(AssistantAnswers answers, Conversations conversations) {
		this.answers = answers;
		this.conversations = conversations;
	}

	@PostMapping("/questions")
	@Operation(summary = "Ask the assistant",
			description = "Requires assistant:use. Searches the published documents the member may read (shared "
					+ "with customers for a customer; shared and internal for the staff) and answers only from them, "
					+ "in the language given (en, the default, or es). Without conversationId a new conversation is "
					+ "created, titled with the question; with it, the member's conversation continues, and its newest "
					+ "4 saved turns that fit 6000 characters, citations removed, help understand a follow-up, which is "
					+ "searched alone and after the previous question. The outcome is CONVERSATION, with a short answer "
					+ "and no sources, for a greeting or the like; NO_EVIDENCE, without answer or sources, when the "
					+ "model finds no answer in the excerpts or its answer cites none. Citations of excerpts that were "
					+ "not sent are removed, and the sources are exactly the cited excerpts. The finished turn is saved "
					+ "in the conversation, kept 30 days after its last message; errors and limits are not. The "
					+ "question, the earlier turns and the excerpts go to Google's free Gemini tier, so use demo data "
					+ "only.")
	@ApiResponse(responseCode = "200",
			description = "The answer, the excerpts it cites, numbered as its citations, and the conversation id.")
	@ApiResponse(responseCode = "400",
			description = "A question outside 1 to 1000 characters, a language other than en or es, a malformed "
					+ "conversationId, or no body.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403", description = "The account's role in this organization lacks assistant:use.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404",
			description = "Not an active member of an active organization with this id, or no conversation with "
					+ "this id is the member's: another member's, expired, deleted, or created as staff by a member "
					+ "who is a customer now.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "409", description = "The conversation already has 100 turns: start a new one.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "429",
			description = "A limit of the assistant was reached: questions a day of the member or of the "
					+ "organization, or the global cap. Retry-After and retryAt say when to ask again.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "503",
			description = "The assistant is not available now: no model configured, a provider failed, or the "
					+ "model gave no answer.",
			content = @Content(mediaType = "application/problem+json"))
	Answer ask(@PathVariable UUID organizationId, @RequestBody QuestionRequest request) {
		var language = AnswerLanguage.of(request.language());
		return answers.ask(organizationId, request.question(), language, request.conversationId());
	}

	@GetMapping("/conversations")
	@Operation(summary = "List the member's conversations",
			description = "Requires assistant:use. The member's own conversations in this organization, the latest "
					+ "message first, at most 50, without those expired (30 days after their last message) and, for a "
					+ "customer, without those created while they were staff.")
	@ApiResponse(responseCode = "200", description = "The conversations, without their turns.")
	@ApiResponse(responseCode = "403", description = "The account's role in this organization lacks assistant:use.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "Not an active member of an active organization with this id.",
			content = @Content(mediaType = "application/problem+json"))
	List<Conversations.Summary> conversations(@PathVariable UUID organizationId) {
		return conversations.list(organizationId);
	}

	@GetMapping("/conversations/{conversationId}")
	@Operation(summary = "Open one of the member's conversations",
			description = "Requires assistant:use. Its turns, oldest first, with the answer shown then. Each source "
					+ "is read again from the library with the member's current permissions: one whose document is no "
					+ "longer published or visible to the member, or whose passage changed, comes with available false "
					+ "and only its number.")
	@ApiResponse(responseCode = "200", description = "The conversation and its turns.")
	@ApiResponse(responseCode = "403", description = "The account's role in this organization lacks assistant:use.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404",
			description = "Not an active member of an active organization with this id, or no such conversation "
					+ "of the member's.",
			content = @Content(mediaType = "application/problem+json"))
	Conversations.Detail conversation(@PathVariable UUID organizationId, @PathVariable UUID conversationId) {
		return conversations.open(organizationId, conversationId);
	}

	@DeleteMapping("/conversations/{conversationId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Delete one of the member's conversations",
			description = "Requires assistant:use. Deletes it with its turns, for good.")
	@ApiResponse(responseCode = "204", description = "Deleted.")
	@ApiResponse(responseCode = "403", description = "The account's role in this organization lacks assistant:use.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404",
			description = "Not an active member of an active organization with this id, or no such conversation "
					+ "of the member's.",
			content = @Content(mediaType = "application/problem+json"))
	void deleteConversation(@PathVariable UUID organizationId, @PathVariable UUID conversationId) {
		conversations.delete(organizationId, conversationId);
	}

	@DeleteMapping("/conversations")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Delete all the member's conversations",
			description = "Requires assistant:use. Deletes for good all the member's conversations in this "
					+ "organization, also those hidden from the list. Other members' are not touched.")
	@ApiResponse(responseCode = "204", description = "Deleted, also when there was none.")
	@ApiResponse(responseCode = "403", description = "The account's role in this organization lacks assistant:use.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "Not an active member of an active organization with this id.",
			content = @Content(mediaType = "application/problem+json"))
	void deleteConversations(@PathVariable UUID organizationId) {
		conversations.deleteAll(organizationId);
	}

	@ExceptionHandler(ConversationNotFoundException.class)
	ProblemDetail conversationNotFound(ConversationNotFoundException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "The conversation was not found.");
	}

	@ExceptionHandler(ConversationFullException.class)
	ProblemDetail conversationFull(ConversationFullException ex) {
		var problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
				"The conversation has reached its limit of turns. Start a new one.");
		problem.setProperty("maxTurns", Conversations.MAX_TURNS);
		return problem;
	}

	@ExceptionHandler(InvalidQuestionException.class)
	ProblemDetail invalidQuestion(InvalidQuestionException ex) {
		// The messages are fixed and never carry the question.
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage() + ".");
	}

	@ExceptionHandler(AssistantLimitExceededException.class)
	ResponseEntity<ProblemDetail> limitExceeded(AssistantLimitExceededException ex) {
		var problem = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS,
				"The assistant has reached its limit of questions. Ask again later.");
		problem.setProperty("limit", ex.limit().name());
		problem.setProperty("retryAt", ex.retryAt().toString());
		long seconds = Math.max(1, (Duration.between(Instant.now(), ex.retryAt()).toMillis() + 999) / 1000);
		return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
			.header(HttpHeaders.RETRY_AFTER, Long.toString(seconds))
			.body(problem);
	}

	@ExceptionHandler(AssistantUnavailableException.class)
	ProblemDetail unavailable(AssistantUnavailableException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, "The assistant is not available now.");
	}

	/**
	 * @param question between 1 and 1000 characters
	 * @param language {@code en} or {@code es}; English when absent
	 * @param conversationId the member's conversation to continue, as an earlier answer returned
	 *        it; absent to start a new one
	 */
	record QuestionRequest(String question, String language, UUID conversationId) {
	}
}
