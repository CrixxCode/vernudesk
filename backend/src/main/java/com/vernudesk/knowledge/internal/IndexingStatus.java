package com.vernudesk.knowledge.internal;

/**
 * Whether the chunks of a document match its current content (VD-S3-04 to VD-S3-06). Any change
 * of content sends the document back to {@code PENDING}; the indexing work moves it to
 * {@code PROCESSING} and then to {@code INDEXED} or {@code FAILED}.
 */
enum IndexingStatus {

	PENDING,

	PROCESSING,

	INDEXED,

	FAILED
}
