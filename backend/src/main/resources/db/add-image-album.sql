-- Apply once to an existing DB created from the previous schema. Back up first.
BEGIN;
-- Object metadata only; file bytes remain in private object storage.
CREATE TABLE app.media_objects (
    id uuid PRIMARY KEY,
    owner_id uuid NOT NULL REFERENCES app.users(id),
    object_key varchar(1024) NOT NULL UNIQUE,
    content_type varchar(100) NOT NULL,
    size_bytes bigint NOT NULL CHECK (size_bytes > 0),
    width integer NOT NULL CHECK (width > 0),
    height integer NOT NULL CHECK (height > 0),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (id, owner_id)
);

-- A message can contain at most one optional image.
CREATE TABLE app.message_images (
    message_id uuid PRIMARY KEY REFERENCES app.messages(id),
    media_id uuid NOT NULL UNIQUE REFERENCES app.media_objects(id)
);

-- Entries exist only when the recipient chooses to publish a message.
CREATE UNIQUE INDEX uq_messages_id_recipient ON app.messages (id, recipient_id);
CREATE TABLE app.album_entries (
    owner_id uuid NOT NULL REFERENCES app.users(id),
    message_id uuid NOT NULL,
    show_sender_name boolean NOT NULL DEFAULT false,
    published_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (owner_id, message_id),
    FOREIGN KEY (message_id, owner_id) REFERENCES app.messages(id, recipient_id)
);
CREATE INDEX ix_album_entries_owner_published ON app.album_entries (owner_id, published_at DESC, message_id);

-- Reserved for future profile and album cover uploads; one image per role.
CREATE TABLE app.user_image_slots (
    user_id uuid NOT NULL REFERENCES app.users(id),
    slot varchar(20) NOT NULL CHECK (slot IN ('PROFILE', 'ALBUM_COVER')),
    media_id uuid NOT NULL UNIQUE,
    PRIMARY KEY (user_id, slot),
    FOREIGN KEY (media_id, user_id) REFERENCES app.media_objects(id, owner_id)
);

CREATE TABLE app.daily_image_send_counters (
    sender_id uuid NOT NULL REFERENCES app.users(id),
    counter_date date NOT NULL,
    sent_count integer NOT NULL DEFAULT 0 CHECK (sent_count BETWEEN 0 AND 5),
    PRIMARY KEY (sender_id, counter_date)
);
COMMIT;
