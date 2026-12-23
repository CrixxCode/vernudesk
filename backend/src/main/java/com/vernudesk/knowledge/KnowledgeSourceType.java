package com.vernudesk.knowledge;

/** The kind of document a {@link KnowledgeExcerpt} comes from. */
public enum KnowledgeSourceType {

	/** A text written in the library. */
	ARTICLE,

	/** An uploaded PDF; its excerpts carry a page number. */
	PDF
}
