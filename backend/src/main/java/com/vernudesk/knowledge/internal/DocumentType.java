package com.vernudesk.knowledge.internal;

/** Where the text of a knowledge document comes from (VD-015). */
enum DocumentType {

	/** Text written in VernuDesk. */
	ARTICLE,

	/** A PDF file kept by the storage module; its text is extracted (VD-S3-04). */
	PDF
}
