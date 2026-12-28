-- Login with a code sent by email replaces passwords (ADR-026). Every account now has a proven
-- email, which the existing ones don't. They are test accounts, so they're removed.
DELETE FROM user_service.users;

ALTER TABLE user_service.users
    DROP COLUMN hashed_password,
    DROP COLUMN has_email_verified;

-- The newest code for each email. Not linked to a user: a new user has no account yet.
CREATE TABLE user_service.login_codes (
    email         text        NOT NULL,
    hashed_code   bytea       NOT NULL,
    attempts_left integer     NOT NULL,
    expires_at    timestamptz NOT NULL,

    CONSTRAINT login_codes_pkey PRIMARY KEY (email),
    CONSTRAINT login_codes_email_lowercase_check CHECK (email = lower(email)),
    -- The size of an HMAC-SHA256. A raw code stored by mistake is shorter and gets rejected.
    CONSTRAINT login_codes_hashed_code_length_check CHECK (octet_length(hashed_code) = 32),
    CONSTRAINT login_codes_attempts_left_check CHECK (attempts_left >= 0)
);
