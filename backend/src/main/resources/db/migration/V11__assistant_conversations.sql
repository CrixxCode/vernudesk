-- VD-S5-13: the assistant's saved conversations (ADR-0015, VD-052).
--
-- The minimal version of the conversations of docs/database (ai_conversations, ai_messages),
-- approved under VD-039. Differences, explained in ADR-0015:
-- - a conversation belongs to a membership, not to an account, so nothing moves between
--   memberships or organizations, and only its author reads it (filtered in every query);
-- - it keeps the audience it was created with (STAFF or CUSTOMER): a staff conversation is not
--   shown to an author who is a customer now;
-- - one row per turn (a question and its reply), not one per message and role;
-- - the sources of a turn are references (number, document, chunk) in JSONB, resolved again with
--   the reader's current permissions when the conversation is opened; never a copy of the text;
-- - no assistant types, selected ticket, archive or soft delete: deleting is physical, and
--   conversations whose last message is older than 30 days are purged by the backend.
-- Limits: 50 conversations per membership (enforced by the backend) and 100 turns each.

CREATE SCHEMA assistant;

GRANT USAGE ON SCHEMA assistant TO ${app-role};
ALTER DEFAULT PRIVILEGES IN SCHEMA assistant
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO ${app-role};

CREATE TABLE assistant.conversations (
    id              uuid        NOT NULL DEFAULT public.uuid_generate_v7(),
    organization_id uuid        NOT NULL,
    membership_id   uuid        NOT NULL,
    audience        varchar(10) NOT NULL,
    title           varchar(80) NOT NULL,
    turn_count      integer     NOT NULL DEFAULT 0,
    created_at      timestamptz NOT NULL DEFAULT now(),
    last_message_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_conversations PRIMARY KEY (id),
    CONSTRAINT uq_conversations_org_id UNIQUE (organization_id, id),
    CONSTRAINT fk_conversations_organization
        FOREIGN KEY (organization_id) REFERENCES organizations.organizations (id),
    CONSTRAINT fk_conversations_membership
        FOREIGN KEY (organization_id, membership_id)
        REFERENCES organizations.organization_memberships (organization_id, id),
    CONSTRAINT ck_conversations_audience CHECK (audience IN ('STAFF', 'CUSTOMER')),
    CONSTRAINT ck_conversations_title CHECK (btrim(title) <> ''),
    CONSTRAINT ck_conversations_turn_count CHECK (turn_count BETWEEN 0 AND 100),
    CONSTRAINT ck_conversations_dates CHECK (last_message_at >= created_at)
);

-- A member's conversations, newest first; and the purge of an organization's expired ones.
CREATE INDEX ix_conversations_member
    ON assistant.conversations (organization_id, membership_id, last_message_at DESC);
CREATE INDEX ix_conversations_expiry
    ON assistant.conversations (organization_id, last_message_at);

CREATE TABLE assistant.conversation_turns (
    id              uuid        NOT NULL DEFAULT public.uuid_generate_v7(),
    organization_id uuid        NOT NULL,
    conversation_id uuid        NOT NULL,
    position        integer     NOT NULL,
    question        text        NOT NULL,
    answer          text,
    outcome         varchar(15) NOT NULL,
    language        varchar(2)  NOT NULL,
    sources         jsonb       NOT NULL DEFAULT '[]'::jsonb,
    created_at      timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_conversation_turns PRIMARY KEY (id),
    CONSTRAINT uq_conversation_turns_position UNIQUE (organization_id, conversation_id, position),
    -- Deleting a conversation removes its turns, which must never outlive it.
    CONSTRAINT fk_conversation_turns_conversation
        FOREIGN KEY (organization_id, conversation_id)
        REFERENCES assistant.conversations (organization_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_conversation_turns_position CHECK (position BETWEEN 1 AND 100),
    CONSTRAINT ck_conversation_turns_question
        CHECK (btrim(question) <> '' AND char_length(question) <= 1000),
    CONSTRAINT ck_conversation_turns_outcome CHECK (outcome IN ('ANSWERED', 'CONVERSATION', 'NO_EVIDENCE')),
    -- Without evidence there is no answer; otherwise there is one, of bounded length.
    CONSTRAINT ck_conversation_turns_answer
        CHECK ((outcome = 'NO_EVIDENCE') = (answer IS NULL)
               AND (answer IS NULL OR (btrim(answer) <> '' AND char_length(answer) <= 20000))),
    CONSTRAINT ck_conversation_turns_language CHECK (language IN ('en', 'es')),
    -- Only an answer has sources.
    CONSTRAINT ck_conversation_turns_sources
        CHECK (jsonb_typeof(sources) = 'array'
               AND (outcome = 'ANSWERED' OR sources = '[]'::jsonb))
);

ALTER TABLE assistant.conversations ENABLE ROW LEVEL SECURITY;
ALTER TABLE assistant.conversations FORCE ROW LEVEL SECURITY;
ALTER TABLE assistant.conversation_turns ENABLE ROW LEVEL SECURITY;
ALTER TABLE assistant.conversation_turns FORCE ROW LEVEL SECURITY;

CREATE POLICY conversations_tenant_isolation ON assistant.conversations
    USING (organization_id = public.current_organization_id())
    WITH CHECK (organization_id = public.current_organization_id());

CREATE POLICY conversation_turns_tenant_isolation ON assistant.conversation_turns
    USING (organization_id = public.current_organization_id())
    WITH CHECK (organization_id = public.current_organization_id());
