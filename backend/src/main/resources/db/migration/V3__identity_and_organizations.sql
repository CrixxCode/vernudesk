-- VD-S1-02: global identity, organizations, memberships and invitations.
-- Runs as the owner role. Table privileges for the runtime role come from the default
-- privileges declared in V2__database_foundation.sql.
--
-- Provisional choices (see ADR-0004):
--   * Organization roles are stored as codes with a CHECK constraint until the RBAC catalog
--     exists (VD-S1-03, pending P-12/P-13).
--   * The single active owner is derived from memberships; organizations has no owner column.

-- User whose own rows the current transaction may read across organizations.
-- The backend sets it with set_config('app.current_user_id', <id>, true) for the
-- authenticated user; like the organization context, it disappears with the transaction.
CREATE FUNCTION public.current_user_id() RETURNS uuid
    LANGUAGE sql
    STABLE
    PARALLEL SAFE
AS $$
    SELECT NULLIF(current_setting('app.current_user_id', true), '')::uuid
$$;

-- Global identity (VD-010). Not owned by any organization, so it has no RLS: the backend
-- needs to find accounts by email before any organization is known (login, invitations).
CREATE TABLE identity.users (
    id               uuid         NOT NULL DEFAULT public.uuid_generate_v7(),
    email_normalized varchar(320) NOT NULL,
    display_name     varchar(200) NOT NULL,
    status           varchar(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at       timestamptz  NOT NULL DEFAULT now(),
    updated_at       timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uq_users_email_normalized UNIQUE (email_normalized),
    CONSTRAINT ck_users_email_normalized
        CHECK (email_normalized = lower(btrim(email_normalized)) AND email_normalized LIKE '_%@_%'),
    CONSTRAINT ck_users_display_name CHECK (btrim(display_name) <> ''),
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'DISABLED'))
);

-- Tenants. The row id is the organization id used by the RLS context.
CREATE TABLE organizations.organizations (
    id         uuid         NOT NULL DEFAULT public.uuid_generate_v7(),
    slug       varchar(63)  NOT NULL,
    name       varchar(200) NOT NULL,
    status     varchar(20)  NOT NULL,
    created_at timestamptz  NOT NULL DEFAULT now(),
    updated_at timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT pk_organizations PRIMARY KEY (id),
    CONSTRAINT uq_organizations_slug UNIQUE (slug),
    CONSTRAINT ck_organizations_slug CHECK (slug ~ '^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$'),
    CONSTRAINT ck_organizations_name CHECK (btrim(name) <> ''),
    CONSTRAINT ck_organizations_status
        CHECK (status IN ('PENDING', 'ACTIVE', 'SUSPENDED', 'ARCHIVED', 'PENDING_DELETION'))
);

-- One membership per account and organization, each with its own role and status (VD-010, VD-021).
CREATE TABLE organizations.organization_memberships (
    id              uuid        NOT NULL DEFAULT public.uuid_generate_v7(),
    organization_id uuid        NOT NULL,
    user_id         uuid        NOT NULL,
    role            varchar(20) NOT NULL,
    status          varchar(20) NOT NULL DEFAULT 'ACTIVE',
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_organization_memberships PRIMARY KEY (id),
    CONSTRAINT uq_organization_memberships_org_id UNIQUE (organization_id, id),
    CONSTRAINT uq_organization_memberships_org_user UNIQUE (organization_id, user_id),
    CONSTRAINT fk_organization_memberships_organization
        FOREIGN KEY (organization_id) REFERENCES organizations.organizations (id),
    CONSTRAINT fk_organization_memberships_user
        FOREIGN KEY (user_id) REFERENCES identity.users (id),
    CONSTRAINT ck_organization_memberships_role CHECK (role IN ('OWNER', 'ADMIN', 'AGENT', 'CUSTOMER')),
    CONSTRAINT ck_organization_memberships_status CHECK (status IN ('ACTIVE', 'DISABLED'))
);

-- At most one active owner per organization (VD-021).
CREATE UNIQUE INDEX uq_organization_memberships_active_owner
    ON organizations.organization_memberships (organization_id)
    WHERE role = 'OWNER' AND status = 'ACTIVE';

-- "Organizations of this account" (VD-S1-06) looks memberships up by user.
CREATE INDEX ix_organization_memberships_user ON organizations.organization_memberships (user_id);

-- Invitations (VD-011). Only a hash of the token is stored; the token itself is never persisted.
-- invited_by_membership_id is NULL when the platform operator invites the first owner or
-- administrator (VD-023); otherwise it must be a membership of the same organization.
CREATE TABLE organizations.organization_invitations (
    id                       uuid         NOT NULL DEFAULT public.uuid_generate_v7(),
    organization_id          uuid         NOT NULL,
    email_normalized         varchar(320) NOT NULL,
    role                     varchar(20)  NOT NULL,
    invited_by_membership_id uuid,
    token_hash               bytea        NOT NULL,
    status                   varchar(20)  NOT NULL DEFAULT 'PENDING',
    expires_at               timestamptz  NOT NULL,
    accepted_at              timestamptz,
    created_at               timestamptz  NOT NULL DEFAULT now(),
    updated_at               timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT pk_organization_invitations PRIMARY KEY (id),
    CONSTRAINT uq_organization_invitations_org_id UNIQUE (organization_id, id),
    CONSTRAINT uq_organization_invitations_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_organization_invitations_organization
        FOREIGN KEY (organization_id) REFERENCES organizations.organizations (id),
    CONSTRAINT fk_organization_invitations_invited_by
        FOREIGN KEY (organization_id, invited_by_membership_id)
        REFERENCES organizations.organization_memberships (organization_id, id),
    CONSTRAINT ck_organization_invitations_email_normalized
        CHECK (email_normalized = lower(btrim(email_normalized)) AND email_normalized LIKE '_%@_%'),
    CONSTRAINT ck_organization_invitations_role CHECK (role IN ('OWNER', 'ADMIN', 'AGENT', 'CUSTOMER')),
    CONSTRAINT ck_organization_invitations_token_hash CHECK (octet_length(token_hash) = 32),
    CONSTRAINT ck_organization_invitations_status
        CHECK (status IN ('PENDING', 'ACCEPTED', 'REVOKED', 'EXPIRED')),
    CONSTRAINT ck_organization_invitations_accepted
        CHECK ((status = 'ACCEPTED') = (accepted_at IS NOT NULL)),
    CONSTRAINT ck_organization_invitations_expiry CHECK (expires_at > created_at)
);

-- At most one pending invitation per email and organization.
CREATE UNIQUE INDEX uq_organization_invitations_pending_email
    ON organizations.organization_invitations (organization_id, email_normalized)
    WHERE status = 'PENDING';

-- Row-level security (VD-025). Every table has a tenant policy on the organization context.
-- Memberships and organizations add a read-only policy for the authenticated user, so the
-- backend can list an account's organizations and validate a membership before binding the
-- organization context. Writes always require the organization context.
ALTER TABLE organizations.organizations ENABLE ROW LEVEL SECURITY;
ALTER TABLE organizations.organizations FORCE ROW LEVEL SECURITY;
ALTER TABLE organizations.organization_memberships ENABLE ROW LEVEL SECURITY;
ALTER TABLE organizations.organization_memberships FORCE ROW LEVEL SECURITY;
ALTER TABLE organizations.organization_invitations ENABLE ROW LEVEL SECURITY;
ALTER TABLE organizations.organization_invitations FORCE ROW LEVEL SECURITY;

CREATE POLICY organizations_tenant_isolation ON organizations.organizations
    USING (id = public.current_organization_id())
    WITH CHECK (id = public.current_organization_id());

CREATE POLICY organization_memberships_tenant_isolation ON organizations.organization_memberships
    USING (organization_id = public.current_organization_id())
    WITH CHECK (organization_id = public.current_organization_id());

CREATE POLICY organization_invitations_tenant_isolation ON organizations.organization_invitations
    USING (organization_id = public.current_organization_id())
    WITH CHECK (organization_id = public.current_organization_id());

-- The user sees all of their own memberships, whatever their status, so the backend can
-- tell a disabled membership apart from a missing one.
CREATE POLICY organization_memberships_own_read ON organizations.organization_memberships
    FOR SELECT
    USING (user_id = public.current_user_id());

-- The user sees only organizations where their membership is active.
CREATE POLICY organizations_member_read ON organizations.organizations
    FOR SELECT
    USING (EXISTS (
        SELECT 1
        FROM organizations.organization_memberships m
        WHERE m.organization_id = organizations.id
          AND m.user_id = public.current_user_id()
          AND m.status = 'ACTIVE'
    ));
