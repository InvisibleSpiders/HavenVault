CREATE TABLE IF NOT EXISTS havenvault_server_bank_refunds (
    original_transaction_id INTEGER      NOT NULL PRIMARY KEY,
    refund_transaction_id   INTEGER      NOT NULL,
    actor_name              VARCHAR(64)  NOT NULL,
    reason                  VARCHAR(255) NOT NULL,
    created_at              TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (original_transaction_id) REFERENCES havenvault_server_bank_transactions(id),
    FOREIGN KEY (refund_transaction_id) REFERENCES havenvault_server_bank_transactions(id)
);
