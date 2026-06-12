CREATE TABLE IF NOT EXISTS havenvault_server_bank_ledger (
    ledger_id   INTEGER       NOT NULL PRIMARY KEY CHECK (ledger_id = 1),
    balance     DECIMAL(20,2) NOT NULL DEFAULT 0.00,
    created_at  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO havenvault_server_bank_ledger (ledger_id, balance)
SELECT 1, 0.00
WHERE NOT EXISTS (
    SELECT 1 FROM havenvault_server_bank_ledger WHERE ledger_id = 1
);

CREATE TABLE IF NOT EXISTS havenvault_server_bank_transactions (
    id            INTEGER       NOT NULL PRIMARY KEY AUTOINCREMENT,
    type          VARCHAR(40)   NOT NULL,
    amount        DECIMAL(20,2) NOT NULL,
    balance_after DECIMAL(20,2) NOT NULL,
    player_id     VARCHAR(36)   NULL,
    player_name   VARCHAR(64)   NULL,
    actor_name    VARCHAR(64)   NULL,
    reason        VARCHAR(255)  NULL,
    created_at    TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_havenvault_server_bank_transactions_created
    ON havenvault_server_bank_transactions (created_at DESC, id DESC);

CREATE INDEX IF NOT EXISTS idx_havenvault_server_bank_transactions_player
    ON havenvault_server_bank_transactions (player_id);
