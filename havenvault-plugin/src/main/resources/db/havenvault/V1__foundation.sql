CREATE TABLE IF NOT EXISTS havenvault_schema_metadata (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    schema_version INTEGER NOT NULL,
    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO havenvault_schema_metadata (id, schema_version)
VALUES (1, 1)
ON CONFLICT(id) DO UPDATE SET
    schema_version = excluded.schema_version;

CREATE TABLE IF NOT EXISTS havenvault_server_bank_state (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    reserved_global_interest_bonus TEXT NOT NULL DEFAULT '0',
    updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO havenvault_server_bank_state (id)
VALUES (1)
ON CONFLICT(id) DO NOTHING;
