-- Remove copied chat content from existing outbox records, retaining delivery
-- identifiers, states and receipts. This does NOT encrypt legacy chat_messages.
UPDATE push_outbox SET title='New message',body='Open Chat to read it.'
WHERE message_id IS NOT NULL;
