CREATE TABLE user_service.users (
    id                 uuid        NOT NULL,
    email              text        NOT NULL,
    display_name       text        NOT NULL,
    hashed_password    text        NOT NULL,
    has_email_verified boolean     NOT NULL,
    created_at         timestamptz NOT NULL,
    updated_at         timestamptz NOT NULL,

    CONSTRAINT users_pkey PRIMARY KEY (id),
    -- Also creates the index used to look up a user by email
    CONSTRAINT users_email_key UNIQUE (email),
    -- Without this, Anna@x.se and anna@x.se could be two accounts
    CONSTRAINT users_email_lowercase_check CHECK (email = lower(email))
);
