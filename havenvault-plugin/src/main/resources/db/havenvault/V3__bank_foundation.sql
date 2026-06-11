CREATE TABLE IF NOT EXISTS havenvault_bank_accounts (
    player_id          VARCHAR(36)    NOT NULL PRIMARY KEY,
    balance            DECIMAL(20,2)  NOT NULL DEFAULT 0.00,
    balance_cap        DECIMAL(20,2)  NOT NULL DEFAULT 1000000.00,
    streak_days        INTEGER        NOT NULL DEFAULT 0,
    rate_modifier      DECIMAL(10,6)  NOT NULL DEFAULT 0.000000,
    last_accrual_date  DATE           NULL,
    created_at         TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS havenvault_bank_upgrades (
    player_id    VARCHAR(36)  NOT NULL,
    upgrade_id   VARCHAR(64)  NOT NULL,
    purchased_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (player_id, upgrade_id)
);
