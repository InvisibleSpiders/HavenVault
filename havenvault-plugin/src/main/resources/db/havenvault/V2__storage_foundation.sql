CREATE TABLE IF NOT EXISTS havenvault_storage_slots (
    player_id VARCHAR(36) NOT NULL,
    slot_index INTEGER NOT NULL,
    capacity_limit BIGINT NULL,
    unlimited_capacity BOOLEAN NOT NULL DEFAULT FALSE,
    item_fingerprint VARCHAR(128) NULL,
    item_blob LONGBLOB NULL,
    quantity BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (player_id, slot_index)
);
