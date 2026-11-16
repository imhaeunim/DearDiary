ALTER TABLE app.album_entries ADD COLUMN IF NOT EXISTS show_image boolean NOT NULL DEFAULT true;
ALTER TABLE app.album_entries ADD COLUMN IF NOT EXISTS show_text boolean NOT NULL DEFAULT true;
