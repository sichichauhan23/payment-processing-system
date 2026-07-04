CREATE EXTENSION IF NOT EXISTS "pgcrypto";

CREATE TABLE wallets (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     VARCHAR(255) NOT NULL UNIQUE,
    balance     NUMERIC(19, 4) NOT NULL DEFAULT 0,
    currency    VARCHAR(3) NOT NULL,
    version     BIGINT NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_wallet_balance_non_negative CHECK (balance >= 0)
);

CREATE TABLE transactions (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    idempotency_key   VARCHAR(128) NOT NULL UNIQUE,
    user_id           VARCHAR(255) NOT NULL,
    type              VARCHAR(20) NOT NULL,
    status            VARCHAR(20) NOT NULL,
    amount            NUMERIC(19, 4) NOT NULL,
    currency          VARCHAR(3) NOT NULL,
    gateway_reference VARCHAR(255),
    failure_reason    TEXT,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_transaction_amount_positive CHECK (amount > 0)
);

CREATE INDEX idx_transactions_idempotency_key ON transactions (idempotency_key);
CREATE INDEX idx_transactions_status ON transactions (status);
CREATE INDEX idx_transactions_user_id ON transactions (user_id);

-- Ledger entries are append-only: no UPDATE/DELETE grants in a real deployment,
-- enforced here at minimum by having no update-relevant columns beyond created_at.
CREATE TABLE ledger_entries (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    transaction_id UUID NOT NULL REFERENCES transactions (id),
    wallet_id      UUID NOT NULL REFERENCES wallets (id),
    entry_type     VARCHAR(10) NOT NULL CHECK (entry_type IN ('DEBIT', 'CREDIT')),
    amount         NUMERIC(19, 4) NOT NULL CHECK (amount > 0),
    balance_after  NUMERIC(19, 4) NOT NULL,
    currency       VARCHAR(3) NOT NULL,
    description    TEXT,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_ledger_wallet_id ON ledger_entries (wallet_id);
CREATE INDEX idx_ledger_transaction_id ON ledger_entries (transaction_id);

CREATE TABLE webhook_events (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    gateway_event_id  VARCHAR(255) NOT NULL UNIQUE,
    event_type        VARCHAR(100) NOT NULL,
    transaction_id    UUID NOT NULL REFERENCES transactions (id),
    raw_payload       TEXT,
    processed         BOOLEAN NOT NULL DEFAULT FALSE,
    received_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    processed_at      TIMESTAMPTZ
);

CREATE INDEX idx_webhook_gateway_event_id ON webhook_events (gateway_event_id);
