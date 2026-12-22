package com.vernudesk.knowledge.internal;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Runs the {@link DocumentIndexer} every few seconds inside the monolith (ADR-0010). It can be
 * turned off with {@code vernudesk.knowledge.indexing.scheduler-enabled=false}, as the tests do
 * so that they call the indexer themselves.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnBooleanProperty(name = "vernudesk.knowledge.indexing.scheduler-enabled", matchIfMissing = true)
class IndexingScheduler {

	private final DocumentIndexer indexer;

	IndexingScheduler(DocumentIndexer indexer) {
		this.indexer = indexer;
	}

	@Scheduled(fixedDelayString = "${vernudesk.knowledge.indexing.poll-interval:PT5S}")
	void indexPendingDocuments() {
		while (indexer.runOnce() == DocumentIndexer.BATCH_SIZE) {
			// a full batch: there may be more waiting
		}
	}
}
