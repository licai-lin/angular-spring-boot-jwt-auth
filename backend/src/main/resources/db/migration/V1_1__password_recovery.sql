ALTER TABLE users
    ADD COLUMN password_version BIGINT NOT NULL DEFAULT 0 CHECK (password_version >= 0),
    ADD COLUMN reset_token_hash VARCHAR(64) UNIQUE,
    ADD COLUMN reset_expires_at TIMESTAMPTZ,
    ADD CONSTRAINT ck_reset_token_pair CHECK ((reset_token_hash IS NULL) = (reset_expires_at IS NULL));
