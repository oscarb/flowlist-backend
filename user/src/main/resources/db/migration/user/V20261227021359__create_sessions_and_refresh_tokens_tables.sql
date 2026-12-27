-- One row per login. Revoking it makes every refresh token in the session useless.
CREATE TABLE user_service.sessions (
    id         uuid        NOT NULL,
    user_id    uuid        NOT NULL,
    created_at timestamptz NOT NULL,
    revoked_at timestamptz,

    CONSTRAINT sessions_pkey PRIMARY KEY (id),
    CONSTRAINT sessions_user_id_fkey FOREIGN KEY (user_id)
        REFERENCES user_service.users (id) ON DELETE CASCADE
);

-- Postgres doesn't index foreign keys by itself
CREATE INDEX sessions_user_id_idx ON user_service.sessions (user_id);

-- One row per login and per refresh. Used rows are kept, so using a token twice can be detected.
CREATE TABLE user_service.refresh_tokens (
    id           uuid        NOT NULL,
    session_id   uuid        NOT NULL,
    hashed_token bytea       NOT NULL,
    expires_at   timestamptz NOT NULL,
    used_at      timestamptz,
    created_at   timestamptz NOT NULL,

    CONSTRAINT refresh_tokens_pkey PRIMARY KEY (id),
    CONSTRAINT refresh_tokens_session_id_fkey FOREIGN KEY (session_id)
        REFERENCES user_service.sessions (id) ON DELETE CASCADE,
    -- Also creates the index used to look up a token
    CONSTRAINT refresh_tokens_hashed_token_key UNIQUE (hashed_token),
    -- The size of a SHA-256 hash. A raw token stored by mistake is longer and gets rejected.
    CONSTRAINT refresh_tokens_hashed_token_length_check CHECK (octet_length(hashed_token) = 32)
);

CREATE INDEX refresh_tokens_session_id_idx ON user_service.refresh_tokens (session_id);
