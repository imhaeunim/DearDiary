-- Apply once to an existing database before deploying guest diary writing.
ALTER TABLE app.messages ALTER COLUMN sender_id DROP NOT NULL;
