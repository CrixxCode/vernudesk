package com.vernudesk.knowledge.internal;

import org.springframework.context.ApplicationContext;

/**
 * Lets tests of other modules run the indexing queue, which is internal to {@code knowledge}, so
 * that they can go from an uploaded PDF to the assistant's answer without writing chunks or
 * vectors themselves. Test code only: the application never reaches the indexer from outside.
 */
public final class KnowledgeIndexingForTests {

	private KnowledgeIndexingForTests() {
	}

	/**
	 * Processes every job that is due now, as the scheduler would; the context needs an embedding
	 * model.
	 */
	public static void runQueue(ApplicationContext context) {
		var indexer = context.getBean(DocumentIndexer.class);
		while (indexer.runOnce() > 0) {
			// Until no job is due.
		}
	}

	/** A real PDF with one page per text, each line on its own line of the page. */
	public static byte[] pdfWithPages(String... pages) {
		return TestPdfs.withPages(pages);
	}
}
