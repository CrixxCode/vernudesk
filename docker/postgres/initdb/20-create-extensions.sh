#!/bin/sh
# VD-S3-05 (ADR-0011, VD-047): PostgreSQL extensions that need a superuser.
#
# pgvector is not a trusted extension, so neither the owner role that runs Flyway nor the
# application role may create it. The official image runs this script once, as the bootstrap
# superuser, when the data volume is initialised; Testcontainers runs the same script.
# Migration V10 checks that the extension exists before it creates the vector table.

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<'EOSQL'
CREATE EXTENSION IF NOT EXISTS vector;
EOSQL
