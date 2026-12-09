#!/bin/sh
# VD-S1-01: database roles for VernuDesk.
#
# The official PostgreSQL image runs this script once, as the bootstrap superuser,
# when the data volume is initialised. It creates:
#   - DB_OWNER_USER: owns the database and every schema object; Flyway migrates with it.
#   - DB_APP_USER:   runtime role of the backend; it has neither SUPERUSER nor BYPASSRLS,
#                    so row-level security policies always apply to it.
# Passwords are read with \getenv so they never appear in the psql command line.

: "${DB_OWNER_USER:?DB_OWNER_USER is required}"
: "${DB_OWNER_PASSWORD:?DB_OWNER_PASSWORD is required}"
: "${DB_APP_USER:?DB_APP_USER is required}"
: "${DB_APP_PASSWORD:?DB_APP_PASSWORD is required}"

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<'EOSQL'
\getenv db_name POSTGRES_DB
\getenv owner_user DB_OWNER_USER
\getenv owner_password DB_OWNER_PASSWORD
\getenv app_user DB_APP_USER
\getenv app_password DB_APP_PASSWORD

CREATE ROLE :"owner_user" LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS
    PASSWORD :'owner_password';
CREATE ROLE :"app_user" LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS
    PASSWORD :'app_password';

-- The owner role becomes the database owner, which also makes it the owner of the
-- public schema (pg_database_owner) where Flyway keeps its history table.
ALTER DATABASE :"db_name" OWNER TO :"owner_user";
EOSQL
