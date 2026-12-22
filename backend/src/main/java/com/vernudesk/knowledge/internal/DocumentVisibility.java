package com.vernudesk.knowledge.internal;

/**
 * Who may read a knowledge document (VD-015). Internal documents are for the organization's staff
 * ({@code knowledge:read_internal}); shared ones also for its customers ({@code knowledge:read_shared}),
 * once published. The customer assistant only retrieves shared content.
 */
enum DocumentVisibility {

	INTERNAL,

	SHARED_WITH_CUSTOMERS
}
