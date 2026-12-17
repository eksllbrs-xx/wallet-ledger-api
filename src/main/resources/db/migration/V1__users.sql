-- People who can sign in. Emails are compared case-insensitively: the unique index is on lower(email).
CREATE TABLE users (
    id            uuid PRIMARY KEY,
    email         text        NOT NULL CHECK (length(email) BETWEEN 3 AND 254),
    password_hash text        NOT NULL,
    full_name     text        NOT NULL CHECK (length(full_name) BETWEEN 1 AND 100),
    role          text        NOT NULL CHECK (role IN ('CUSTOMER', 'ADMIN')),
    created_at    timestamptz NOT NULL
);

CREATE UNIQUE INDEX users_email_lower_uk ON users (lower(email));
