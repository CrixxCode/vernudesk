-- VD-S3-05: embeddings of knowledge chunks (ADR-0011, VD-047).
--
-- Each chunk gets one vector of 768 dimensions from the embedding model named in the row
-- (Gemini gemini-embedding-001 on its free tier). Changing model or dimension takes a new
-- migration and a full reindex. Vectors may reveal part of the text they come from, so they
-- are organization data: the table has row-level security and the API never returns them.
-- Who may read a chunk is still decided by its document (organization, publication and
-- visibility), which retrieval joins before ranking by distance.

-- pgvector is not a trusted extension: the database superuser creates it when the volume is
-- initialised (docker/postgres/initdb/20-create-extensions.sh). Fail with a clear message
-- instead of a permission error halfway through.
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'vector') THEN
        RAISE EXCEPTION 'The pgvector extension is missing: a superuser must run CREATE EXTENSION vector '
            'in this database (see docker/postgres/initdb/20-create-extensions.sh)';
    END IF;
END
$$;

CREATE TABLE knowledge.knowledge_chunk_embeddings (
    chunk_id        uuid         NOT NULL,
    organization_id uuid         NOT NULL,
    model           varchar(100) NOT NULL,
    embedding       vector(768)  NOT NULL,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT pk_knowledge_chunk_embeddings PRIMARY KEY (chunk_id),
    -- Replacing the chunks of a document, or deleting it, removes their vectors.
    CONSTRAINT fk_knowledge_chunk_embeddings_chunk
        FOREIGN KEY (organization_id, chunk_id)
        REFERENCES knowledge.knowledge_chunks (organization_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_knowledge_chunk_embeddings_model CHECK (btrim(model) <> '')
);

-- Approximate nearest neighbours by cosine distance.
CREATE INDEX ix_knowledge_chunk_embeddings_hnsw
    ON knowledge.knowledge_chunk_embeddings USING hnsw (embedding vector_cosine_ops);

ALTER TABLE knowledge.knowledge_chunk_embeddings ENABLE ROW LEVEL SECURITY;
ALTER TABLE knowledge.knowledge_chunk_embeddings FORCE ROW LEVEL SECURITY;

CREATE POLICY knowledge_chunk_embeddings_tenant_isolation ON knowledge.knowledge_chunk_embeddings
    USING (organization_id = public.current_organization_id())
    WITH CHECK (organization_id = public.current_organization_id());

-- From now on an indexed document has its vectors. Documents indexed before this migration have
-- none: send them back to the queue once, with a new generation. The documents table forces
-- row-level security even on its owner, so this migration lifts FORCE for these two statements
-- only and restores it before the transaction ends; if anything fails, all of it rolls back.
ALTER TABLE knowledge.knowledge_documents NO FORCE ROW LEVEL SECURITY;

UPDATE knowledge.knowledge_documents
SET indexing_status = 'PENDING', indexed_at = NULL, indexing_generation = indexing_generation + 1,
    updated_at = now()
WHERE indexing_status = 'INDEXED';

INSERT INTO knowledge.indexing_jobs (organization_id, document_id, generation)
SELECT organization_id, id, indexing_generation
FROM knowledge.knowledge_documents
WHERE indexing_status = 'PENDING'
ON CONFLICT (document_id) DO UPDATE
SET generation = EXCLUDED.generation, attempts = 0, available_at = now(), locked_until = NULL,
    updated_at = now();

ALTER TABLE knowledge.knowledge_documents FORCE ROW LEVEL SECURITY;
