-- VD-S1-01: database foundation for Sprint 1.
-- Runs as the owner role. ${app-role} is the unprivileged runtime role of the backend.

-- One schema per domain module (VD-026). Tables arrive with their own stories.
CREATE SCHEMA identity;
CREATE SCHEMA organizations;

-- The runtime role may use the schemas and read/write rows of tables created later by
-- the owner. It cannot create objects. TRUNCATE is deliberately not granted because it
-- is not subject to row-level security.
GRANT USAGE ON SCHEMA identity, organizations TO ${app-role};
ALTER DEFAULT PRIVILEGES IN SCHEMA identity
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO ${app-role};
ALTER DEFAULT PRIVILEGES IN SCHEMA organizations
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO ${app-role};

-- UUID v7 (RFC 9562) for primary keys (VD-027). PostgreSQL 17 has no native uuidv7():
-- take a random UUID v4, overwrite its first 48 bits with the Unix time in milliseconds
-- and turn the version nibble from 4 (0100) into 7 (0111). The variant bits stay RFC 9562.
-- Provisional solution for P-15; replace with the native function after a PostgreSQL upgrade.
CREATE FUNCTION public.uuid_generate_v7() RETURNS uuid
    LANGUAGE sql
    VOLATILE
    PARALLEL SAFE
AS $$
    SELECT encode(
        set_bit(
            set_bit(
                overlay(uuid_send(gen_random_uuid())
                        PLACING substring(int8send(floor(extract(epoch FROM clock_timestamp()) * 1000)::bigint) FROM 3)
                        FROM 1 FOR 6),
                52, 1),
            53, 1),
        'hex')::uuid
$$;

-- Organization whose rows the current transaction may access (VD-025).
-- The backend sets it with set_config('app.current_organization_id', <id>, true) after
-- verifying membership; the value disappears when the transaction ends. Without a value
-- the function returns NULL, so tenant policies match no rows.
CREATE FUNCTION public.current_organization_id() RETURNS uuid
    LANGUAGE sql
    STABLE
    PARALLEL SAFE
AS $$
    SELECT NULLIF(current_setting('app.current_organization_id', true), '')::uuid
$$;
