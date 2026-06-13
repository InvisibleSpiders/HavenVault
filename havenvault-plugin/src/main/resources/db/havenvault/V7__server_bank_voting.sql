CREATE TABLE IF NOT EXISTS havenvault_server_bank_votes (
    id             INTEGER       NOT NULL PRIMARY KEY AUTOINCREMENT,
    event_id       VARCHAR(80)   NOT NULL,
    display_name   VARCHAR(120)  NOT NULL,
    summary        VARCHAR(255)  NOT NULL,
    cost           DECIMAL(20,2) NOT NULL,
    reroll_cost    DECIMAL(20,2) NULL,
    reroll_allowed BOOLEAN       NOT NULL DEFAULT 0,
    status         VARCHAR(32)   NOT NULL DEFAULT 'ACTIVE',
    event_snapshot TEXT          NOT NULL,
    created_at     TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    closes_at      TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_havenvault_server_bank_votes_one_active
    ON havenvault_server_bank_votes (status)
    WHERE status = 'ACTIVE';

CREATE TABLE IF NOT EXISTS havenvault_server_bank_ballots (
    vote_id     INTEGER      NOT NULL,
    player_id   VARCHAR(36)  NOT NULL,
    player_name VARCHAR(64)  NOT NULL,
    choice      VARCHAR(16)  NOT NULL,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (vote_id, player_id),
    FOREIGN KEY (vote_id) REFERENCES havenvault_server_bank_votes(id)
);

CREATE TABLE IF NOT EXISTS havenvault_server_bank_vote_results (
    vote_id      INTEGER     NOT NULL PRIMARY KEY,
    outcome      VARCHAR(32) NOT NULL,
    yes_votes    INTEGER     NOT NULL,
    no_votes     INTEGER     NOT NULL,
    reroll_votes INTEGER     NOT NULL,
    reason       VARCHAR(255) NOT NULL,
    resolved_at  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (vote_id) REFERENCES havenvault_server_bank_votes(id)
);

CREATE TABLE IF NOT EXISTS havenvault_server_bank_event_executions (
    id          INTEGER      NOT NULL PRIMARY KEY AUTOINCREMENT,
    vote_id     INTEGER      NOT NULL,
    event_id    VARCHAR(80)  NOT NULL,
    action_type VARCHAR(40)  NOT NULL,
    status      VARCHAR(32)  NOT NULL,
    details     TEXT         NOT NULL,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (vote_id) REFERENCES havenvault_server_bank_votes(id)
);

CREATE TABLE IF NOT EXISTS havenvault_server_bank_reward_queue (
    id          INTEGER      NOT NULL PRIMARY KEY AUTOINCREMENT,
    vote_id     INTEGER      NOT NULL,
    event_id    VARCHAR(80)  NOT NULL,
    player_id   VARCHAR(36)  NOT NULL,
    player_name VARCHAR(64)  NOT NULL,
    reward_type VARCHAR(40)  NOT NULL,
    payload     TEXT         NOT NULL,
    status      VARCHAR(32)  NOT NULL DEFAULT 'QUEUED',
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at  TIMESTAMP    NOT NULL,
    claimed_at  TIMESTAMP    NULL,
    expired_at  TIMESTAMP    NULL,
    FOREIGN KEY (vote_id) REFERENCES havenvault_server_bank_votes(id)
);

CREATE INDEX IF NOT EXISTS idx_havenvault_server_bank_reward_queue_player
    ON havenvault_server_bank_reward_queue (player_id, status, expires_at);

CREATE TABLE IF NOT EXISTS havenvault_server_bank_interest_boosts (
    id           INTEGER       NOT NULL PRIMARY KEY AUTOINCREMENT,
    vote_id      INTEGER       NOT NULL,
    display_name VARCHAR(120)  NOT NULL,
    rate         DECIMAL(12,6) NOT NULL,
    starts_at    TIMESTAMP     NOT NULL,
    expires_at   TIMESTAMP     NOT NULL,
    created_at   TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (vote_id) REFERENCES havenvault_server_bank_votes(id)
);

CREATE INDEX IF NOT EXISTS idx_havenvault_server_bank_interest_boosts_active
    ON havenvault_server_bank_interest_boosts (starts_at, expires_at);
