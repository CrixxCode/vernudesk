-- VD-S1-03: RBAC catalog and permission matrix v1 (VD-022, VD-023, VD-036, ADR-0006).
-- Runs as the owner role. The catalog lives in the organizations schema (P-12) and only
-- changes through migrations: the runtime role can read it but never write it.
--
-- The catalog is global (no organization_id), so it has no RLS, like identity.users. The
-- scope of every role and permission is enforced by composite foreign keys: a platform
-- permission can never be granted to an organization role, nor the other way round.

CREATE TABLE organizations.roles (
    id         uuid         NOT NULL DEFAULT public.uuid_generate_v7(),
    scope      varchar(20)  NOT NULL,
    code       varchar(50)  NOT NULL,
    name       varchar(100) NOT NULL,
    is_system  boolean      NOT NULL DEFAULT true,
    created_at timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT pk_roles PRIMARY KEY (id),
    CONSTRAINT uq_roles_scope_code UNIQUE (scope, code),
    CONSTRAINT uq_roles_id_scope UNIQUE (id, scope),
    CONSTRAINT ck_roles_scope CHECK (scope IN ('PLATFORM', 'ORGANIZATION')),
    CONSTRAINT ck_roles_code CHECK (code ~ '^[A-Z][A-Z_]*$')
);

CREATE TABLE organizations.permissions (
    id          uuid         NOT NULL DEFAULT public.uuid_generate_v7(),
    scope       varchar(20)  NOT NULL,
    code        varchar(100) NOT NULL,
    description varchar(200) NOT NULL,
    created_at  timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT pk_permissions PRIMARY KEY (id),
    CONSTRAINT uq_permissions_scope_code UNIQUE (scope, code),
    CONSTRAINT uq_permissions_id_scope UNIQUE (id, scope),
    CONSTRAINT ck_permissions_scope CHECK (scope IN ('PLATFORM', 'ORGANIZATION')),
    -- resource:action in snake_case, for example tickets:read_all.
    CONSTRAINT ck_permissions_code CHECK (code ~ '^[a-z][a-z_]*:[a-z][a-z_]*$')
);

CREATE TABLE organizations.role_permissions (
    role_id       uuid        NOT NULL,
    permission_id uuid        NOT NULL,
    scope         varchar(20) NOT NULL,
    CONSTRAINT pk_role_permissions PRIMARY KEY (role_id, permission_id),
    CONSTRAINT fk_role_permissions_role
        FOREIGN KEY (role_id, scope) REFERENCES organizations.roles (id, scope),
    CONSTRAINT fk_role_permissions_permission
        FOREIGN KEY (permission_id, scope) REFERENCES organizations.permissions (id, scope)
);

-- Global platform roles (VD-023), independent of organization memberships. Until the
-- mechanism of P-5 exists, only the owner role (migrations or manual SQL) can grant them.
CREATE TABLE organizations.platform_user_roles (
    user_id    uuid        NOT NULL,
    role_id    uuid        NOT NULL,
    role_scope varchar(20) NOT NULL DEFAULT 'PLATFORM',
    granted_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_platform_user_roles PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_platform_user_roles_user FOREIGN KEY (user_id) REFERENCES identity.users (id),
    CONSTRAINT fk_platform_user_roles_role
        FOREIGN KEY (role_id, role_scope) REFERENCES organizations.roles (id, scope),
    CONSTRAINT ck_platform_user_roles_scope CHECK (role_scope = 'PLATFORM')
);

-- The default privileges of V2 grant writes on every new table; the catalog is read-only.
REVOKE INSERT, UPDATE, DELETE ON
    organizations.roles,
    organizations.permissions,
    organizations.role_permissions,
    organizations.platform_user_roles
FROM ${app-role};

-- Seeds: matrix v1 (ADR-0006). Idempotent, so a repeated seed changes nothing.
INSERT INTO organizations.roles (scope, code, name) VALUES
    ('ORGANIZATION', 'OWNER', 'Owner'),
    ('ORGANIZATION', 'ADMIN', 'Administrator'),
    ('ORGANIZATION', 'AGENT', 'Agent'),
    ('ORGANIZATION', 'CUSTOMER', 'Customer'),
    ('PLATFORM', 'PLATFORM_OPERATOR', 'Platform operator')
ON CONFLICT (scope, code) DO NOTHING;

INSERT INTO organizations.permissions (scope, code, description) VALUES
    ('ORGANIZATION', 'organization:read', 'View the basic details of the organization'),
    ('ORGANIZATION', 'members:read', 'List the members of the organization'),
    ('ORGANIZATION', 'members:manage', 'Change the role of and disable AGENT and CUSTOMER memberships'),
    ('ORGANIZATION', 'members:manage_admins', 'Change, disable and grant ADMIN memberships'),
    ('ORGANIZATION', 'invitations:read', 'View pending invitations'),
    ('ORGANIZATION', 'invitations:manage', 'Invite and revoke invitations for AGENT and CUSTOMER'),
    ('ORGANIZATION', 'tickets:create', 'Create tickets as the requester'),
    ('ORGANIZATION', 'tickets:read_own', 'View the tickets the account requested'),
    ('ORGANIZATION', 'tickets:read_all', 'View every ticket of the organization'),
    ('ORGANIZATION', 'tickets:update', 'Change the status and priority of tickets'),
    ('ORGANIZATION', 'tickets:assign', 'Assign tickets to an agent of the organization'),
    ('ORGANIZATION', 'ticket_comments:create_public', 'Add public comments'),
    ('ORGANIZATION', 'ticket_comments:internal', 'Read and write internal notes'),
    ('ORGANIZATION', 'ticket_attachments:upload', 'Attach files to tickets'),
    ('ORGANIZATION', 'ticket_attachments:download', 'Download ticket attachments'),
    ('ORGANIZATION', 'knowledge:read_shared', 'Read content shared with customers'),
    ('ORGANIZATION', 'knowledge:read_internal', 'Read internal content'),
    ('ORGANIZATION', 'knowledge:manage', 'Create, edit, publish and delete articles and PDFs'),
    ('ORGANIZATION', 'assistant:use', 'Use the assistant over readable content'),
    ('ORGANIZATION', 'dashboard:read', 'View the ticket dashboard'),
    ('ORGANIZATION', 'audit:read', 'View the audit trail'),
    ('PLATFORM', 'tenants:create', 'Create organizations'),
    ('PLATFORM', 'tenants:read', 'List organizations (metadata only)'),
    ('PLATFORM', 'tenants:invite_first_admin', 'Invite the first OWNER or ADMIN of an organization')
ON CONFLICT (scope, code) DO NOTHING;

-- A code that does not exist in its scope is dropped by the joins; RbacCatalogIntegrationTests
-- compares the result with the matrix, so a typo here fails the build.
INSERT INTO organizations.role_permissions (role_id, permission_id, scope)
SELECT r.id, p.id, r.scope
FROM (VALUES
    ('ORGANIZATION', 'OWNER', ARRAY[
        'organization:read', 'members:read', 'members:manage', 'members:manage_admins',
        'invitations:read', 'invitations:manage',
        'tickets:create', 'tickets:read_all', 'tickets:update', 'tickets:assign',
        'ticket_comments:create_public', 'ticket_comments:internal',
        'ticket_attachments:upload', 'ticket_attachments:download',
        'knowledge:read_shared', 'knowledge:read_internal', 'knowledge:manage',
        'assistant:use', 'dashboard:read', 'audit:read']),
    ('ORGANIZATION', 'ADMIN', ARRAY[
        'organization:read', 'members:read', 'members:manage',
        'invitations:read', 'invitations:manage',
        'tickets:create', 'tickets:read_all', 'tickets:update', 'tickets:assign',
        'ticket_comments:create_public', 'ticket_comments:internal',
        'ticket_attachments:upload', 'ticket_attachments:download',
        'knowledge:read_shared', 'knowledge:read_internal', 'knowledge:manage',
        'assistant:use', 'dashboard:read', 'audit:read']),
    ('ORGANIZATION', 'AGENT', ARRAY[
        'organization:read', 'members:read',
        'tickets:create', 'tickets:read_all', 'tickets:update', 'tickets:assign',
        'ticket_comments:create_public', 'ticket_comments:internal',
        'ticket_attachments:upload', 'ticket_attachments:download',
        'knowledge:read_shared', 'knowledge:read_internal',
        'assistant:use', 'dashboard:read']),
    ('ORGANIZATION', 'CUSTOMER', ARRAY[
        'organization:read',
        'tickets:create', 'tickets:read_own',
        'ticket_comments:create_public',
        'ticket_attachments:upload', 'ticket_attachments:download',
        'knowledge:read_shared',
        'assistant:use']),
    ('PLATFORM', 'PLATFORM_OPERATOR', ARRAY[
        'tenants:create', 'tenants:read', 'tenants:invite_first_admin'])
) AS matrix(scope, role_code, permission_codes)
CROSS JOIN LATERAL unnest(matrix.permission_codes) AS granted(permission_code)
JOIN organizations.roles r ON r.scope = matrix.scope AND r.code = matrix.role_code
JOIN organizations.permissions p ON p.scope = matrix.scope AND p.code = granted.permission_code
ON CONFLICT DO NOTHING;

-- Memberships and invitations keep the role code (ADR-0004) and now reference the catalog
-- through a constant scope column, which replaces the provisional CHECK. Existing rows
-- already hold valid codes, so no data changes.
ALTER TABLE organizations.organization_memberships
    ADD COLUMN role_scope varchar(20) NOT NULL DEFAULT 'ORGANIZATION'
        CONSTRAINT ck_organization_memberships_role_scope CHECK (role_scope = 'ORGANIZATION'),
    ADD CONSTRAINT fk_organization_memberships_role
        FOREIGN KEY (role_scope, role) REFERENCES organizations.roles (scope, code),
    DROP CONSTRAINT ck_organization_memberships_role;

ALTER TABLE organizations.organization_invitations
    ADD COLUMN role_scope varchar(20) NOT NULL DEFAULT 'ORGANIZATION'
        CONSTRAINT ck_organization_invitations_role_scope CHECK (role_scope = 'ORGANIZATION'),
    ADD CONSTRAINT fk_organization_invitations_role
        FOREIGN KEY (role_scope, role) REFERENCES organizations.roles (scope, code),
    DROP CONSTRAINT ck_organization_invitations_role;
