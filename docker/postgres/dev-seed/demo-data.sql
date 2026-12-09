-- LOCAL DEVELOPMENT ONLY. Never run this script outside the local Compose database: it creates
-- an account with a password published in the repository. It is not a Flyway migration and it
-- is not in initdb/, so nothing runs it automatically (see docs/ARRANQUE_LOCAL.md).
--
-- Demo data:
--   account       admin@demo.vernudesk.test / VernuDesk-Demo-2026  ("Demo Admin")
--   organization  slug "demo", "Demo Organization", ACTIVE
--   membership    the demo account is ADMIN of the demo organization (no OWNER yet)
--
-- Run it as the owner role after the backend has applied the migrations. It is idempotent:
-- running it again keeps the same rows and resets the password, role and statuses.
-- Fixed UUID v7 identifiers (VD-027) keep it idempotent; email or slug collisions with other
-- rows make it fail and roll back instead of overwriting them.

BEGIN;

-- Global account and password (no RLS on identity tables). The hash is bcrypt with the
-- DelegatingPasswordEncoder prefix (ADR-0005).
INSERT INTO identity.users (id, email_normalized, display_name, status)
VALUES ('01a25d08-b68d-77d2-a68d-de74f6806032', 'admin@demo.vernudesk.test', 'Demo Admin', 'ACTIVE')
ON CONFLICT (id) DO UPDATE
    SET status = 'ACTIVE',
        updated_at = now();

INSERT INTO identity.user_password_credentials (user_id, password_hash)
VALUES ('01a25d08-b68d-77d2-a68d-de74f6806032',
        '{bcrypt}$2a$10$9NH4s//oNrvAxaQc8cTGNOm6AKU3ZBlHH63y449v09MsVwO653/Fi')
ON CONFLICT (user_id) DO UPDATE
    SET password_hash = EXCLUDED.password_hash,
        password_changed_at = now(),
        updated_at = now();

-- Organization tables force RLS even for the owner role: bind the organization context for
-- this transaction only, as the backend does (ADR-0003).
SELECT set_config('app.current_organization_id', '01a25d08-b68e-7c42-b1c9-7b919407a02e', true);

INSERT INTO organizations.organizations (id, slug, name, status)
VALUES ('01a25d08-b68e-7c42-b1c9-7b919407a02e', 'demo', 'Demo Organization', 'ACTIVE')
ON CONFLICT (id) DO UPDATE
    SET status = 'ACTIVE',
        updated_at = now();

INSERT INTO organizations.organization_memberships (organization_id, user_id, role, status)
VALUES ('01a25d08-b68e-7c42-b1c9-7b919407a02e', '01a25d08-b68d-77d2-a68d-de74f6806032', 'ADMIN', 'ACTIVE')
ON CONFLICT (organization_id, user_id) DO UPDATE
    SET role = 'ADMIN',
        status = 'ACTIVE',
        updated_at = now();

COMMIT;
