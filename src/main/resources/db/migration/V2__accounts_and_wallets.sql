-- Ledger accounts. A wallet is backed by one WALLET account; SYSTEM accounts (cash-in clearing,
-- fee income, ...) arrive with the ledger in a later migration. Balances are whole centavos.
CREATE TABLE accounts (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code       text        NOT NULL UNIQUE,
    kind       text        NOT NULL CHECK (kind IN ('WALLET', 'SYSTEM')),
    currency   char(3)     NOT NULL DEFAULT 'PHP',
    balance    bigint      NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL,
    -- A wallet can never go below zero; system accounts may (ADR-002).
    CONSTRAINT accounts_wallet_balance_not_negative CHECK (kind <> 'WALLET' OR balance >= 0)
);

CREATE TABLE wallets (
    id         uuid PRIMARY KEY,
    owner_id   uuid        NOT NULL REFERENCES users (id),
    account_id bigint      NOT NULL UNIQUE REFERENCES accounts (id),
    name       text        NOT NULL CHECK (length(name) BETWEEN 1 AND 50),
    status     text        NOT NULL CHECK (status IN ('ACTIVE', 'FROZEN')),
    created_at timestamptz NOT NULL
);

CREATE INDEX wallets_owner_idx ON wallets (owner_id, created_at);

-- Every freeze and unfreeze, with who did it and why (FR-3). Rows are only ever added.
CREATE TABLE wallet_status_changes (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    wallet_id   uuid        NOT NULL REFERENCES wallets (id),
    from_status text        NOT NULL,
    to_status   text        NOT NULL,
    actor       text        NOT NULL,
    reason      text        NOT NULL CHECK (length(reason) BETWEEN 3 AND 200),
    changed_at  timestamptz NOT NULL
);

CREATE INDEX wallet_status_changes_wallet_idx ON wallet_status_changes (wallet_id, id);
