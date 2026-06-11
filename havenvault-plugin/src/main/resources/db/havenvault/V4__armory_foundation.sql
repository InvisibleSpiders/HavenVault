CREATE TABLE IF NOT EXISTS havenvault_armory_sets (
    player_id   VARCHAR(36)  NOT NULL,
    slot_index  INTEGER      NOT NULL,
    name        VARCHAR(64)  NOT NULL DEFAULT '',
    items_blob  BLOB         NULL,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (player_id, slot_index)
);
