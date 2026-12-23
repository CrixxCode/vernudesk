package com.vernudesk.assistant.internal;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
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
 * answers: it changes nothing.
 */
@RestController
@RequestMapping("/api/organizations/{organizationId}/assistant")
@Tag(name = "Assistant")
class AssistantController {

	private final AssistantAnswers answers;

	AssistantController(AssistantAnswers answers) {
		this.answers = answers;
	}

	@PostMapping("/questions")
	@Operation(summary = "Ask the assistant",
			description = "Requires assistant:use. Searches the published documents the member may read (shared "
					+ "with customers for a customer; shared and internal for the staff) and answers only from them, "
					+ "in the language given (en, the default, or es). The outcome is NO_EVIDENCE, without answer or "
					+ "sources, when no excerpt is close enough to the question, the model finds no answer in them, or "
					+ "its answer cites none. Citations of excerpts that were not sent are removed, and the sources are "
					+ "exactly the cited excerpts. One question at a time; nothing is stored, and the "
					+ "question and the excerpts go to Google's free Gemini tier, so use demo data only.")
	@ApiResponse(responseCode = "200", description = "The answer and the excerpts it cites, numbered as its citations.")
	@ApiResponse(responseCode = "400",
			description = "A question outside 1 to 1000 characters, a language other than en or es, or no body.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "403", description = "The account's role in this organization lacks assistant:use.",
			content = @Content(mediaType = "application/problem+json"))
	@ApiResponse(responseCode = "404", description = "Not an active member of an active organization with this id.",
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
		return answers.ask(organizationId, request.question(), language);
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
	 */
	record QuestionRequest(String question, String language) {
	}
}
