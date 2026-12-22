package com.vernudesk.knowledge.internal;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.vernudesk.knowledge.internal.TextChunker.Section;

/**
 * Extracts the text of a PDF, page by page, treating the file as hostile (ADR-0010, VD-046): the
 * parser's working data goes to temporary files instead of memory, and the number of pages, the
 * amount of text and the time spent are limited. Every problem with the file ends in an
 * {@link IndexingFailure}; nothing in the content is interpreted. There is no OCR.
 */
@Component
class PdfTextExtractor {

	static final int MAX_PAGES = 300;
	static final int MAX_CHARACTERS = 1_000_000;
	static final Duration TIMEOUT = Duration.ofSeconds(60);

	private final int maxPages;
	private final int maxCharacters;
	private final Duration timeout;

	@Autowired
	PdfTextExtractor() {
		this(MAX_PAGES, MAX_CHARACTERS, TIMEOUT);
	}

	/** Other limits, for tests. */
	PdfTextExtractor(int maxPages, int maxCharacters, Duration timeout) {
		this.maxPages = maxPages;
		this.maxCharacters = maxCharacters;
		this.timeout = timeout;
	}

	/**
	 * The text of each page that has some, normalized; pages are numbered from 1.
	 *
	 * @throws IndexingFailure if the file is not a readable PDF, is encrypted, exceeds a limit or
	 *         has no text at all
	 */
	List<Section> extract(byte[] content) {
		var deadline = System.nanoTime() + timeout.toNanos();
		try (var pdf = Loader.loadPDF(content, "", null, null, IOUtils.createTempFileOnlyStreamCache())) {
			if (pdf.isEncrypted()) {
				throw IndexingFailure.encrypted();
			}
			var pages = pdf.getNumberOfPages();
			if (pages > maxPages) {
				throw IndexingFailure.tooManyPages(maxPages);
			}
			var stripper = new PDFTextStripper();
			var sections = new ArrayList<Section>();
			var characters = 0;
			for (var page = 1; page <= pages; page++) {
				requireTime(deadline);
				stripper.setStartPage(page);
				stripper.setEndPage(page);
				var text = TextChunker.normalize(stripper.getText(pdf));
				characters += text.length();
				if (characters > maxCharacters) {
					throw IndexingFailure.tooMuchText(maxCharacters);
				}
				if (!text.isEmpty()) {
					sections.add(new Section(page, text));
				}
			}
			requireTime(deadline);
			if (sections.isEmpty()) {
				throw IndexingFailure.noText();
			}
			return sections;
		}
		catch (InvalidPasswordException ex) {
			throw IndexingFailure.encrypted();
		}
		catch (IOException | RuntimeException ex) {
			if (ex instanceof IndexingFailure failure) {
				throw failure;
			}
			// A malformed file can make the parser fail in many ways; none of them is worth retrying.
			throw IndexingFailure.unreadable();
		}
	}

	private void requireTime(long deadline) {
		if (System.nanoTime() - deadline > 0) {
			throw IndexingFailure.tooSlow(timeout.toSeconds());
		}
	}
}
