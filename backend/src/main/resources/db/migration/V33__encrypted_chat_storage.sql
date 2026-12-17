ALTER TABLE chat_messages DROP CONSTRAINT chat_messages_body_check;
ALTER TABLE chat_messages ALTER COLUMN body TYPE TEXT;
ALTER TABLE chat_messages ADD COLUMN body_encryption_version SMALLINT NOT NULL DEFAULT 0;
-- The FK may become NULL when a quoted message is deleted. Preserve the original
-- authenticated context so that deletion does not destroy the reply's body.
ALTER TABLE chat_messages ADD COLUMN body_reply_context BIGINT;
UPDATE chat_messages SET body_reply_context=reply_to_id;
ALTER TABLE chat_messages ADD CONSTRAINT chat_reply_context_check
 CHECK(reply_to_id IS NULL OR reply_to_id IS NOT DISTINCT FROM body_reply_context);
ALTER TABLE chat_messages ADD CONSTRAINT chat_messages_encrypted_body_check CHECK (
 (body_encryption_version=0 AND length(btrim(body)) BETWEEN 1 AND 1000) OR
 (body_encryption_version=1 AND body LIKE 'enc:v1:%' AND length(body) BETWEEN 48 AND 6000)
);
-- Startup backfills version 0 using the configured server key, in resumable batches.
-- New application writes explicitly use version 1. Old writers are not compatible.
CREATE FUNCTION require_encrypted_chat_body() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF NEW.body_encryption_version<>1 THEN
  RAISE EXCEPTION 'Chat writers must use encrypted storage' USING ERRCODE='23514';
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER encrypted_chat_writes BEFORE INSERT OR UPDATE OF body,body_encryption_version
ON chat_messages FOR EACH ROW EXECUTE FUNCTION require_encrypted_chat_body();
