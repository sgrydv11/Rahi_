-- Normal-looking random phone numbers can belong to real subscribers. Synthetic
-- identities use explicit non-phone labels, never the login/verification field.
DROP TRIGGER users_chat_display_number ON users;
ALTER TABLE users DROP CONSTRAINT users_chat_display_number_check;
ALTER TABLE users ALTER COLUMN chat_display_number TYPE varchar(40);
CREATE OR REPLACE FUNCTION assign_chat_display_number() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF NEW.email LIKE 'demo%@demo.hoopr.test' OR NEW.email LIKE '%@qa.example.test' THEN
  NEW.mobile_number:=NULL;
  NEW.mobile_verified:=false;
  NEW.chat_display_number:='demo-'||replace(NEW.id::text,'-','');
 ELSE
  NEW.chat_display_number:=NULL;
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER users_chat_display_number BEFORE INSERT OR UPDATE OF mobile_number,chat_display_number,email
 ON users FOR EACH ROW EXECUTE FUNCTION assign_chat_display_number();
UPDATE users SET chat_display_number=chat_display_number;
ALTER TABLE users ADD CONSTRAINT users_chat_display_number_check
 CHECK(chat_display_number IS NULL OR chat_display_number ~ '^demo-[0-9a-f]{32}$');
