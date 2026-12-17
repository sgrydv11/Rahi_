-- Runtime paths may append audit events, never rewrite or remove history.
-- This does not replace an independent external log sink or DBA access controls.
CREATE FUNCTION protect_admin_audit() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 RAISE EXCEPTION 'Administrator audit history is append-only' USING ERRCODE='42501';
END $$;
CREATE TRIGGER admin_audit_immutable BEFORE UPDATE OR DELETE OR TRUNCATE
 ON admin_audit_events FOR EACH STATEMENT EXECUTE FUNCTION protect_admin_audit();
