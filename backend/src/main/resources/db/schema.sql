-- 개발용 현재 스키마. 구조 변경 시 로컬 DB를 초기화하고 다시 생성한다.
CREATE SCHEMA IF NOT EXISTS app;

CREATE TABLE app.users (
    id uuid PRIMARY KEY,
    nickname varchar(30) NOT NULL,
    public_id varchar(30),
    CONSTRAINT ck_users_public_id_format CHECK (public_id IS NULL OR public_id ~ '^[a-z0-9][a-z0-9._-]{3,29}$'),
    status varchar(20) NOT NULL DEFAULT 'ACTIVE',
    role varchar(20) NOT NULL DEFAULT 'USER',
    accepts_messages boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    suspended_at timestamptz,
    deleted_at timestamptz,
    CONSTRAINT ck_users_nickname_not_blank CHECK (btrim(nickname) <> ''),
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'DELETED')),
    CONSTRAINT ck_users_role CHECK (role IN ('USER', 'ADMIN')),
    CONSTRAINT ck_users_status_timestamps CHECK (
        (status <> 'SUSPENDED' OR suspended_at IS NOT NULL)
        AND (status <> 'DELETED' OR deleted_at IS NOT NULL)
    )
);

CREATE TABLE app.oauth_accounts (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES app.users(id),
    provider varchar(30) NOT NULL,
    provider_user_id varchar(255) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_login_at timestamptz,
    CONSTRAINT uq_oauth_accounts_provider_identity UNIQUE (provider, provider_user_id),
    CONSTRAINT uq_oauth_accounts_user_provider UNIQUE (user_id, provider),
    CONSTRAINT ck_oauth_accounts_provider_not_blank CHECK (btrim(provider) <> ''),
    CONSTRAINT ck_oauth_accounts_provider_user_id_not_blank CHECK (btrim(provider_user_id) <> '')
);

CREATE TABLE app.phone_bindings (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES app.users(id),
    phone_hmac bytea NOT NULL,
    phone_ciphertext bytea NOT NULL,
    encryption_key_version smallint NOT NULL,
    verification_source varchar(30) NOT NULL,
    verified_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    revoked_at timestamptz,
    CONSTRAINT ck_phone_bindings_key_version CHECK (encryption_key_version > 0),
    CONSTRAINT ck_phone_bindings_verification_source CHECK (
        verification_source IN ('KAKAO', 'SMS', 'ADMIN', 'UNVERIFIED')
    ),
    CONSTRAINT ck_phone_bindings_revoked_after_verification CHECK (
        revoked_at IS NULL OR revoked_at >= verified_at
    )
);

CREATE UNIQUE INDEX uq_phone_bindings_active_phone
    ON app.phone_bindings (phone_hmac)
    WHERE revoked_at IS NULL;

CREATE UNIQUE INDEX uq_phone_bindings_active_user
    ON app.phone_bindings (user_id)
    WHERE revoked_at IS NULL;

CREATE INDEX ix_phone_bindings_user_history
    ON app.phone_bindings (user_id, created_at DESC);

CREATE TABLE app.messages (
    id uuid PRIMARY KEY,
    sender_id uuid REFERENCES app.users(id),
    recipient_id uuid REFERENCES app.users(id),
    pending_phone_hmac bytea,
    anonymous boolean NOT NULL DEFAULT false,
    request_fingerprint bytea,
    body varchar(1000) NOT NULL,
    sender_display_name varchar(30) NOT NULL,
    idempotency_key varchar(100) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    read_at timestamptz,
    sender_deleted_at timestamptz,
    recipient_deleted_at timestamptz,
    CONSTRAINT ck_messages_recipient_or_pending CHECK ((recipient_id IS NOT NULL AND pending_phone_hmac IS NULL) OR (recipient_id IS NULL AND pending_phone_hmac IS NOT NULL)),
    CONSTRAINT uq_messages_sender_idempotency UNIQUE (sender_id, idempotency_key),
    CONSTRAINT ck_messages_different_users CHECK (sender_id <> recipient_id),
    CONSTRAINT ck_messages_body_not_blank CHECK (btrim(body) <> ''),
    CONSTRAINT ck_messages_sender_name_not_blank CHECK (btrim(sender_display_name) <> ''),
    CONSTRAINT ck_messages_read_after_created CHECK (read_at IS NULL OR read_at >= created_at),
    CONSTRAINT ck_messages_sender_deleted_after_created CHECK (
        sender_deleted_at IS NULL OR sender_deleted_at >= created_at
    ),
    CONSTRAINT ck_messages_recipient_deleted_after_created CHECK (
        recipient_deleted_at IS NULL OR recipient_deleted_at >= created_at
    )
);

CREATE INDEX ix_messages_recipient_inbox
    ON app.messages (recipient_id, created_at DESC, id DESC)
    WHERE recipient_deleted_at IS NULL;

CREATE INDEX ix_messages_sender_outbox
    ON app.messages (sender_id, created_at DESC, id DESC)
    WHERE sender_deleted_at IS NULL;

CREATE INDEX ix_messages_recipient_unread
    ON app.messages (recipient_id, created_at DESC)
    WHERE recipient_deleted_at IS NULL AND read_at IS NULL;

CREATE TABLE app.blocks (
    blocker_id uuid NOT NULL REFERENCES app.users(id),
    blocked_id uuid NOT NULL REFERENCES app.users(id),
    block_ref uuid NOT NULL DEFAULT gen_random_uuid() UNIQUE,
    mode varchar(20) NOT NULL DEFAULT 'ALL',
    source_message_id uuid REFERENCES app.messages(id),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (blocker_id, blocked_id),
    CONSTRAINT ck_blocks_mode CHECK (mode IN ('ANONYMOUS', 'ALL')),
    CONSTRAINT ck_blocks_different_users CHECK (blocker_id <> blocked_id)
);

CREATE INDEX ix_blocks_blocked_user ON app.blocks (blocked_id);

CREATE TABLE app.reports (
    id uuid PRIMARY KEY,
    reporter_id uuid NOT NULL REFERENCES app.users(id),
    message_id uuid NOT NULL REFERENCES app.messages(id),
    reason varchar(30) NOT NULL,
    details varchar(1000),
    status varchar(20) NOT NULL DEFAULT 'OPEN',
    resolution_note varchar(1000),
    assigned_admin_id uuid REFERENCES app.users(id),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_at timestamptz,
    CONSTRAINT uq_reports_reporter_message UNIQUE (reporter_id, message_id),
    CONSTRAINT ck_reports_reason CHECK (
        reason IN ('HARASSMENT', 'SPAM', 'THREAT', 'PERSONAL_INFO', 'OTHER')
    ),
    CONSTRAINT ck_reports_status CHECK (status IN ('OPEN', 'IN_REVIEW', 'RESOLVED', 'DISMISSED')),
    CONSTRAINT ck_reports_details_not_blank CHECK (details IS NULL OR btrim(details) <> ''),
    CONSTRAINT ck_reports_resolution_note_not_blank CHECK (
        resolution_note IS NULL OR btrim(resolution_note) <> ''
    ),
    CONSTRAINT ck_reports_resolution_state CHECK (
        (status IN ('RESOLVED', 'DISMISSED') AND resolved_at IS NOT NULL)
        OR (status IN ('OPEN', 'IN_REVIEW') AND resolved_at IS NULL)
    )
);

CREATE INDEX ix_reports_admin_queue
    ON app.reports (status, created_at ASC, id ASC);

CREATE TABLE app.daily_send_counters (
    sender_id uuid NOT NULL REFERENCES app.users(id),
    counter_date date NOT NULL,
    sent_count integer NOT NULL DEFAULT 0,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (sender_id, counter_date),
    CONSTRAINT ck_daily_send_counters_non_negative CHECK (sent_count >= 0)
);

COMMENT ON COLUMN app.phone_bindings.phone_hmac IS
    'HMAC of the normalized E.164 phone number; never a plain or unsalted hash';
COMMENT ON COLUMN app.phone_bindings.phone_ciphertext IS
    'AEAD ciphertext including nonce and authentication tag; format is application-versioned';
COMMENT ON COLUMN app.messages.sender_display_name IS
    'Custom anonymous sender name, or nickname snapshot at send time';
COMMENT ON COLUMN app.messages.idempotency_key IS
    'Client request key scoped to sender';


CREATE TABLE app.spring_session (
    primary_id char(36) NOT NULL,
    session_id char(36) NOT NULL,
    creation_time bigint NOT NULL,
    last_access_time bigint NOT NULL,
    max_inactive_interval integer NOT NULL,
    expiry_time bigint NOT NULL,
    principal_name varchar(100),
    CONSTRAINT spring_session_pk PRIMARY KEY (primary_id)
);

CREATE UNIQUE INDEX spring_session_ix1 ON app.spring_session (session_id);
CREATE INDEX spring_session_ix2 ON app.spring_session (expiry_time);
CREATE INDEX spring_session_ix3 ON app.spring_session (principal_name);

CREATE TABLE app.spring_session_attributes (
    session_primary_id char(36) NOT NULL,
    attribute_name varchar(200) NOT NULL,
    attribute_bytes bytea NOT NULL,
    CONSTRAINT spring_session_attributes_pk PRIMARY KEY (session_primary_id, attribute_name),
    CONSTRAINT spring_session_attributes_fk FOREIGN KEY (session_primary_id)
        REFERENCES app.spring_session(primary_id) ON DELETE CASCADE
);


CREATE TABLE app.password_credentials (
    user_id uuid PRIMARY KEY REFERENCES app.users(id),
    login_id varchar(30) NOT NULL,
    password_hash varchar(100) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_password_credentials_login_id UNIQUE (login_id),
    CONSTRAINT ck_password_credentials_login_id CHECK (
        login_id ~ '^[a-z0-9][a-z0-9._-]{3,29}$'
    ),
    CONSTRAINT ck_password_credentials_hash_not_blank CHECK (btrim(password_hash) <> '')
);


CREATE UNIQUE INDEX uq_users_public_id ON app.users (public_id) WHERE public_id IS NOT NULL;
CREATE INDEX ix_messages_pending_phone ON app.messages (pending_phone_hmac) WHERE recipient_id IS NULL;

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
	show_image boolean NOT NULL DEFAULT true,
	show_text boolean NOT NULL DEFAULT true,
    owner_id uuid NOT NULL REFERENCES app.users(id),
    message_id uuid NOT NULL,
    show_sender_name boolean NOT NULL DEFAULT false,
    sort_order bigint NOT NULL DEFAULT 0,
    published_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (owner_id, message_id),
    FOREIGN KEY (message_id, owner_id) REFERENCES app.messages(id, recipient_id)
);
CREATE INDEX ix_album_entries_owner_published ON app.album_entries (owner_id, published_at DESC, message_id);
CREATE INDEX ix_album_entries_owner_order ON app.album_entries (owner_id, sort_order, message_id);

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
