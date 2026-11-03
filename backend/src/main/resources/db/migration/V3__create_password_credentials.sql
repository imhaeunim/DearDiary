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

ALTER TABLE app.phone_bindings
    DROP CONSTRAINT ck_phone_bindings_verification_source;

ALTER TABLE app.phone_bindings
    ADD CONSTRAINT ck_phone_bindings_verification_source CHECK (
        verification_source IN ('KAKAO', 'SMS', 'ADMIN', 'UNVERIFIED')
    );

COMMENT ON TABLE app.password_credentials IS
    'Temporary ID/password credentials; removable after social login migration';
