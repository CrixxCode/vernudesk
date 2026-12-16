-- LOCAL DEVELOPMENT ONLY. Never run this script outside the local Compose database: it creates
-- accounts with a password published in the repository. It is not a Flyway migration and it
-- is not in initdb/, so nothing runs it automatically (see docs/ARRANQUE_LOCAL.md).
--
-- Demo data (every account uses the password VernuDesk-Demo-2026):
--   organization  slug "demo", "Demo Organization", ACTIVE
--   owner@demo.vernudesk.test     "Demo Owner"     OWNER of the demo organization
--   admin@demo.vernudesk.test     "Demo Admin"     ADMIN of the demo organization
--   agent@demo.vernudesk.test     "Demo Agent"     AGENT of the demo organization
--   customer@demo.vernudesk.test  "Demo Customer"  CUSTOMER of the demo organization
--   operator@demo.vernudesk.test  "Demo Operator"  PLATFORM_OPERATOR, no membership (VD-023)
--
-- Run it as the owner role after the backend has applied the migrations (it needs V5, the
-- RBAC catalog). It is idempotent: running it again keeps the same rows and resets passwords,
-- roles and statuses. Fixed UUID v7 identifiers (VD-027) keep it idempotent; email or slug
-- collisions with other rows, or another active owner in the demo organization, make it fail
-- and roll back instead of overwriting them.

BEGIN;

-- Global accounts and passwords (no RLS on identity tables). The hash is bcrypt with the
-- DelegatingPasswordEncoder prefix (ADR-0005); every demo account shares it.
INSERT INTO identity.users (id, email_normalized, display_name, status) VALUES
    ('01a25d37-0766-7060-ad79-c19839a64977', 'owner@demo.vernudesk.test', 'Demo Owner', 'ACTIVE'),
    ('01a25d08-b68d-77d2-a68d-de74f6806032', 'admin@demo.vernudesk.test', 'Demo Admin', 'ACTIVE'),
    ('01a25d37-0767-71dc-b558-657213327da8', 'agent@demo.vernudesk.test', 'Demo Agent', 'ACTIVE'),
    ('01a25d37-0768-7f7f-9f6a-2a7f80b4a349', 'customer@demo.vernudesk.test', 'Demo Customer', 'ACTIVE'),
    ('01a25d37-0769-721c-a267-abaf777b6145', 'operator@demo.vernudesk.test', 'Demo Operator', 'ACTIVE')
ON CONFLICT (id) DO UPDATE
    SET status = 'ACTIVE',
        updated_at = now();

INSERT INTO identity.user_password_credentials (user_id, password_hash)
SELECT id, '{bcrypt}$2a$10$9NH4s//oNrvAxaQc8cTGNOm6AKU3ZBlHH63y449v09MsVwO653/Fi'
FROM (VALUES
    ('01a25d37-0766-7060-ad79-c19839a64977'::uuid),
    ('01a25d08-b68d-77d2-a68d-de74f6806032'::uuid),
    ('01a25d37-0767-71dc-b558-657213327da8'::uuid),
    ('01a25d37-0768-7f7f-9f6a-2a7f80b4a349'::uuid),
    ('01a25d37-0769-721c-a267-abaf777b6145'::uuid)
) AS demo(id)
ON CONFLICT (user_id) DO UPDATE
    SET password_hash = EXCLUDED.password_hash,
        password_changed_at = now(),
        updated_at = now();

-- Platform role (VD-023). Only the owner role can grant it until P-5 decides the mechanism.
INSERT INTO organizations.platform_user_roles (user_id, role_id)
SELECT '01a25d37-0769-721c-a267-abaf777b6145', id
FROM organizations.roles
WHERE scope = 'PLATFORM' AND code = 'PLATFORM_OPERATOR'
ON CONFLICT (user_id, role_id) DO NOTHING;

-- Organization tables force RLS even for the owner role: bind the organization context for
-- this transaction only, as the backend does (ADR-0003).
SELECT set_config('app.current_organization_id', '01a25d08-b68e-7c42-b1c9-7b919407a02e', true);

INSERT INTO organizations.organizations (id, slug, name, status)
VALUES ('01a25d08-b68e-7c42-b1c9-7b919407a02e', 'demo', 'Demo Organization', 'ACTIVE')
ON CONFLICT (id) DO UPDATE
    SET status = 'ACTIVE',
        updated_at = now();

INSERT INTO organizations.organization_memberships (organization_id, user_id, role, status) VALUES
    ('01a25d08-b68e-7c42-b1c9-7b919407a02e', '01a25d37-0766-7060-ad79-c19839a64977', 'OWNER', 'ACTIVE'),
    ('01a25d08-b68e-7c42-b1c9-7b919407a02e', '01a25d08-b68d-77d2-a68d-de74f6806032', 'ADMIN', 'ACTIVE'),
    ('01a25d08-b68e-7c42-b1c9-7b919407a02e', '01a25d37-0767-71dc-b558-657213327da8', 'AGENT', 'ACTIVE'),
    ('01a25d08-b68e-7c42-b1c9-7b919407a02e', '01a25d37-0768-7f7f-9f6a-2a7f80b4a349', 'CUSTOMER', 'ACTIVE')
ON CONFLICT (organization_id, user_id) DO UPDATE
    SET role = EXCLUDED.role,
        status = 'ACTIVE',
        updated_at = now();

COMMIT;
