-- Apply once to an existing database after taking a backup.
BEGIN;
ALTER TABLE app.album_entries ADD COLUMN sort_order bigint NOT NULL DEFAULT 0;
WITH ordered AS (
    SELECT owner_id, message_id, row_number() OVER (PARTITION BY owner_id ORDER BY published_at DESC, message_id DESC) AS position
    FROM app.album_entries
)
UPDATE app.album_entries a SET sort_order = ordered.position
FROM ordered WHERE a.owner_id = ordered.owner_id AND a.message_id = ordered.message_id;
CREATE INDEX ix_album_entries_owner_order ON app.album_entries (owner_id, sort_order, message_id);
COMMIT;
