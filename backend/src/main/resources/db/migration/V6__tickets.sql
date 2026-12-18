-- VD-S2-01: tickets and their comments (VD-012, VD-039).
--
-- Scope of the MVP: statuses NEW, IN_PROGRESS, RESOLVED and CLOSED; priorities LOW, MEDIUM and
-- HIGH; comments PUBLIC or INTERNAL. The wider catalog of docs/database (types, categories,
-- teams, URGENT, readable codes, status catalog) is out of scope until approved (VD-039).
-- Attachments arrive with VD-S2-05, together with the storage decision (P-4).
--
-- People are referenced by membership, not by user: composite foreign keys on
-- (organization_id, membership_id) guarantee that the requester, the assignee and every comment
-- author belong to the ticket's organization. Which roles may be assigned is a domain rule of the
-- tickets module (VD-S2-03).

CREATE SCHEMA tickets;

GRANT USAGE ON SCHEMA tickets TO ${app-role};
ALTER DEFAULT PRIVILEGES IN SCHEMA tickets
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO ${app-role};

CREATE TABLE tickets.tickets (
    id                      uuid         NOT NULL DEFAULT public.uuid_generate_v7(),
    organization_id         uuid         NOT NULL,
    requester_membership_id uuid         NOT NULL,
    assignee_membership_id  uuid,
    subject                 varchar(200) NOT NULL,
    description             text         NOT NULL,
    status                  varchar(20)  NOT NULL DEFAULT 'NEW',
    priority                varchar(20)  NOT NULL DEFAULT 'MEDIUM',
    created_at              timestamptz  NOT NULL DEFAULT now(),
    updated_at              timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT pk_tickets PRIMARY KEY (id),
    CONSTRAINT uq_tickets_org_id UNIQUE (organization_id, id),
    CONSTRAINT fk_tickets_organization
        FOREIGN KEY (organization_id) REFERENCES organizations.organizations (id),
    CONSTRAINT fk_tickets_requester
        FOREIGN KEY (organization_id, requester_membership_id)
        REFERENCES organizations.organization_memberships (organization_id, id),
    CONSTRAINT fk_tickets_assignee
        FOREIGN KEY (organization_id, assignee_membership_id)
        REFERENCES organizations.organization_memberships (organization_id, id),
    CONSTRAINT ck_tickets_subject CHECK (btrim(subject) <> ''),
    CONSTRAINT ck_tickets_description CHECK (btrim(description) <> '' AND char_length(description) <= 20000),
    CONSTRAINT ck_tickets_status CHECK (status IN ('NEW', 'IN_PROGRESS', 'RESOLVED', 'CLOSED')),
    CONSTRAINT ck_tickets_priority CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH'))
);

-- A customer's own tickets, the organization's queue by status, and an agent's assignments.
CREATE INDEX ix_tickets_requester ON tickets.tickets (organization_id, requester_membership_id, created_at DESC);
CREATE INDEX ix_tickets_status ON tickets.tickets (organization_id, status, created_at DESC);
CREATE INDEX ix_tickets_assignee ON tickets.tickets (organization_id, assignee_membership_id)
    WHERE assignee_membership_id IS NOT NULL;

CREATE TABLE tickets.ticket_comments (
    id                   uuid        NOT NULL DEFAULT public.uuid_generate_v7(),
    organization_id      uuid        NOT NULL,
    ticket_id            uuid        NOT NULL,
    author_membership_id uuid        NOT NULL,
    visibility           varchar(20) NOT NULL,
    body                 text        NOT NULL,
    created_at           timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_ticket_comments PRIMARY KEY (id),
    CONSTRAINT uq_ticket_comments_org_id UNIQUE (organization_id, id),
    CONSTRAINT fk_ticket_comments_ticket
        FOREIGN KEY (organization_id, ticket_id) REFERENCES tickets.tickets (organization_id, id),
    CONSTRAINT fk_ticket_comments_author
        FOREIGN KEY (organization_id, author_membership_id)
        REFERENCES organizations.organization_memberships (organization_id, id),
    CONSTRAINT ck_ticket_comments_visibility CHECK (visibility IN ('PUBLIC', 'INTERNAL')),
    CONSTRAINT ck_ticket_comments_body CHECK (btrim(body) <> '' AND char_length(body) <= 20000)
);

CREATE INDEX ix_ticket_comments_ticket ON tickets.ticket_comments (organization_id, ticket_id, created_at);

ALTER TABLE tickets.tickets ENABLE ROW LEVEL SECURITY;
ALTER TABLE tickets.tickets FORCE ROW LEVEL SECURITY;
ALTER TABLE tickets.ticket_comments ENABLE ROW LEVEL SECURITY;
ALTER TABLE tickets.ticket_comments FORCE ROW LEVEL SECURITY;

CREATE POLICY tickets_tenant_isolation ON tickets.tickets
    USING (organization_id = public.current_organization_id())
    WITH CHECK (organization_id = public.current_organization_id());

CREATE POLICY ticket_comments_tenant_isolation ON tickets.ticket_comments
    USING (organization_id = public.current_organization_id())
    WITH CHECK (organization_id = public.current_organization_id());
