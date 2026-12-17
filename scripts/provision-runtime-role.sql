-- Operator-only, NOT a Flyway migration. Run against the application's dedicated
-- database as its existing migration owner. Supply runtime_password privately
-- through psql variable input; never commit a value or log the invocation.
-- This script intentionally fails if the role already exists; it never resets
-- an existing account's password. Check provider role-creation policy first.
\set ON_ERROR_STOP on
\if :{?runtime_password}
\else
  \echo 'Provide runtime_password privately before running this script.'
  \quit 3
\endif
BEGIN;
CREATE ROLE flexirides_runtime LOGIN PASSWORD :'runtime_password'
  NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS NOINHERIT;
SELECT format('GRANT CONNECT ON DATABASE %I TO flexirides_runtime', current_database()) \gexec
GRANT USAGE ON SCHEMA public TO flexirides_runtime;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO flexirides_runtime;
REVOKE UPDATE, DELETE, TRUNCATE ON admin_audit_events FROM flexirides_runtime;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO flexirides_runtime;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
  GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO flexirides_runtime;
ALTER DEFAULT PRIVILEGES IN SCHEMA public
  GRANT USAGE, SELECT ON SEQUENCES TO flexirides_runtime;
DO $$ BEGIN
 IF has_schema_privilege('flexirides_runtime','public','CREATE') THEN
  RAISE EXCEPTION 'public schema grants CREATE indirectly. Review PUBLIC privileges before retrying; transaction rolled back.';
 END IF;
END $$;
COMMIT;
-- Run scripts/audit-db-isolation.sql using the NEW runtime connection before
-- deployment. It should own no app tables and have no elevated role flags.
-- Set DB_USERNAME/DB_PASSWORD to runtime credentials, MIGRATION_DB_* to the
-- existing owner connection and SPRING_PROFILES_ACTIVE=isolated together.
-- Keep owner credentials private; test migration + application CRUD in staging,
-- then health/auth/booking smoke with a rollback plan. No live change is made
-- merely by adding this file or the optional application-isolated profile.
