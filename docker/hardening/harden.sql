-- Database-level hardening for the Athena audit trail and the inputs of verifiable scores.
-- Run as the schema OWNER (not as the application role), after the application has created the schema once:
--   psql -U athena -d athena_dev -v app_password='...' -f docker/hardening/harden.sql
-- Idempotent. Creates a non-owner runtime role `athena_app` and makes the integrity-relevant tables append-only for it.
--
-- What this does and does not give you:
--  * athena_app (the role the application runs as) can INSERT and SELECT on the append-only tables, but UPDATE, DELETE and
--    TRUNCATE are refused by PostgreSQL ("permission denied"), so an application bug or SQL injection through the app cannot
--    rewrite them.
--  * A BEFORE UPDATE/DELETE/TRUNCATE trigger additionally blocks the table OWNER; it can be removed by the owner (or a
--    superuser) with ALTER TABLE ... DISABLE TRIGGER, so it is a guard rail, not protection against a malicious DBA. Against
--    that, rely on signed checkpoints kept outside the database (see AuditCheckpointService).
--  * audit_chain_head must stay UPDATE-able (every audit append advances it); it is protected by the hash chain + checkpoints.
--  * Scores (productivity_scores) stay writable because they are recomputed; their integrity comes from the stored input/result
--    hashes and GET /productivity/scores/{id}/verify, not from privileges.

\set ON_ERROR_STOP on

SELECT format('CREATE ROLE athena_app LOGIN PASSWORD %L', :'app_password')
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'athena_app') \gexec
SELECT format('ALTER ROLE athena_app PASSWORD %L', :'app_password') \gexec
SELECT format('GRANT CONNECT ON DATABASE %I TO athena_app', current_database()) \gexec

GRANT USAGE ON SCHEMA public TO athena_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO athena_app;
GRANT USAGE, SELECT, UPDATE ON ALL SEQUENCES IN SCHEMA public TO athena_app;
ALTER ROLE athena_app NOCREATEDB NOCREATEROLE NOSUPERUSER;

-- Append-only for the runtime role.
REVOKE UPDATE, DELETE, TRUNCATE ON audit_logs, audit_checkpoints, eoffice_events, rule_set_versions, score_weight_sets FROM athena_app;
REVOKE DELETE, TRUNCATE ON audit_chain_head FROM athena_app;

-- Guard rail that also applies to the owner.
CREATE OR REPLACE FUNCTION athena_forbid_mutation() RETURNS trigger LANGUAGE plpgsql AS $fn$
BEGIN
  RAISE EXCEPTION 'table % is append-only (% blocked)', TG_TABLE_NAME, TG_OP USING ERRCODE = 'insufficient_privilege';
END $fn$;

DO $do$
DECLARE t text;
BEGIN
  FOREACH t IN ARRAY ARRAY['audit_logs','audit_checkpoints','eoffice_events','rule_set_versions','score_weight_sets'] LOOP
    EXECUTE format('DROP TRIGGER IF EXISTS %I ON %I', t || '_append_only', t);
    EXECUTE format('CREATE TRIGGER %I BEFORE UPDATE OR DELETE ON %I FOR EACH ROW EXECUTE FUNCTION athena_forbid_mutation()', t || '_append_only', t);
    EXECUTE format('DROP TRIGGER IF EXISTS %I ON %I', t || '_no_truncate', t);
    EXECUTE format('CREATE TRIGGER %I BEFORE TRUNCATE ON %I FOR EACH STATEMENT EXECUTE FUNCTION athena_forbid_mutation()', t || '_no_truncate', t);
  END LOOP;
END $do$;
