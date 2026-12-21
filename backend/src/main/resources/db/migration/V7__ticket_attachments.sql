-- VD-S2-05: attachments of tickets and comments (ADR-0009, VD-043).
--
-- Only metadata lives here: the binary is stored outside PostgreSQL by the storage module, under
-- a key that the backend generates ("{organization_id}/{uuid}") and never derives from the file
-- name. Row-level security protects this row, not the binary: downloads always go through the
-- backend, which authorizes every request.
--
-- An attachment without a comment belongs to the ticket and is public; one with a comment has
-- that comment's visibility. The composite foreign key on (organization_id, ticket_id,
-- comment_id) guarantees that the comment belongs to the same ticket.

ALTER TABLE tickets.ticket_comments
    ADD CONSTRAINT uq_ticket_comments_org_ticket_id UNIQUE (organization_id, ticket_id, id);

CREATE TABLE tickets.ticket_attachments (
    id                     uuid         NOT NULL DEFAULT public.uuid_generate_v7(),
    organization_id        uuid         NOT NULL,
    ticket_id              uuid         NOT NULL,
    comment_id             uuid,
    uploader_membership_id uuid         NOT NULL,
    storage_key            varchar(100) NOT NULL,
    original_filename      varchar(255) NOT NULL,
    content_type           varchar(100) NOT NULL,
    size_bytes             bigint       NOT NULL,
    sha256                 bytea        NOT NULL,
    created_at             timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT pk_ticket_attachments PRIMARY KEY (id),
    CONSTRAINT uq_ticket_attachments_org_id UNIQUE (organization_id, id),
    CONSTRAINT uq_ticket_attachments_storage_key UNIQUE (storage_key),
    CONSTRAINT fk_ticket_attachments_ticket
        FOREIGN KEY (organization_id, ticket_id) REFERENCES tickets.tickets (organization_id, id),
    -- MATCH SIMPLE: not checked when comment_id is null (an attachment of the ticket itself).
    CONSTRAINT fk_ticket_attachments_comment
        FOREIGN KEY (organization_id, ticket_id, comment_id)
        REFERENCES tickets.ticket_comments (organization_id, ticket_id, id),
    CONSTRAINT fk_ticket_attachments_uploader
        FOREIGN KEY (organization_id, uploader_membership_id)
        REFERENCES organizations.organization_memberships (organization_id, id),
    -- The object lives under its organization's prefix, so a key can never point into another one.
    CONSTRAINT ck_ticket_attachments_storage_key
        CHECK (storage_key = organization_id::text || '/' || substr(storage_key, 38)
               AND substr(storage_key, 38) ~ '^[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$'),
    CONSTRAINT ck_ticket_attachments_filename CHECK (btrim(original_filename) <> ''),
    CONSTRAINT ck_ticket_attachments_content_type
        CHECK (content_type IN ('application/pdf', 'image/png', 'image/jpeg', 'image/webp', 'text/plain')),
    -- 10 MB per file (VD-043).
    CONSTRAINT ck_ticket_attachments_size CHECK (size_bytes BETWEEN 1 AND 10485760),
    CONSTRAINT ck_ticket_attachments_sha256 CHECK (octet_length(sha256) = 32)
);

CREATE INDEX ix_ticket_attachments_ticket ON tickets.ticket_attachments (organization_id, ticket_id, created_at);

ALTER TABLE tickets.ticket_attachments ENABLE ROW LEVEL SECURITY;
ALTER TABLE tickets.ticket_attachments FORCE ROW LEVEL SECURITY;

CREATE POLICY ticket_attachments_tenant_isolation ON tickets.ticket_attachments
    USING (organization_id = public.current_organization_id())
    WITH CHECK (organization_id = public.current_organization_id());
