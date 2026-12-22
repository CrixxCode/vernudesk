-- VD-S3-04: the indexing queue of knowledge documents (ADR-0010, VD-046).
--
-- Each change of title, text or file raises the document's indexing generation, so that a run
-- that started before the change can never store its stale result.
--
-- A job tells the background indexer which document to process. It is written in the same
-- transaction as the change of the document (transactional outbox) and claimed with
-- FOR UPDATE SKIP LOCKED. The table has NO row-level security, the only one of its kind among
-- business tables: the indexer has no organization context until it reads one from here. That is
-- why it holds identifiers and scheduling data only, never content or error messages; the reason
-- of a failure is stored on the document, under row-level security. The indexer then binds the
-- job's organization with organizations.BackgroundOrganizationContext before reading anything.

ALTER TABLE knowledge.knowledge_documents
    ADD COLUMN indexing_generation bigint NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_knowledge_documents_generation CHECK (indexing_generation >= 0);

CREATE TABLE knowledge.indexing_jobs (
    id              uuid        NOT NULL DEFAULT public.uuid_generate_v7(),
    organization_id uuid        NOT NULL,
    document_id     uuid        NOT NULL,
    generation      bigint      NOT NULL,
    attempts        integer     NOT NULL DEFAULT 0,
    available_at    timestamptz NOT NULL DEFAULT now(),
    locked_until    timestamptz,
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_indexing_jobs PRIMARY KEY (id),
    -- One job per document: queueing it again resets the existing job.
    CONSTRAINT uq_indexing_jobs_document UNIQUE (document_id),
    CONSTRAINT fk_indexing_jobs_document
        FOREIGN KEY (organization_id, document_id)
        REFERENCES knowledge.knowledge_documents (organization_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_indexing_jobs_generation CHECK (generation >= 0),
    CONSTRAINT ck_indexing_jobs_attempts CHECK (attempts >= 0)
);

-- Jobs ready to be claimed, oldest first.
CREATE INDEX ix_indexing_jobs_available ON knowledge.indexing_jobs (available_at);
