# HavenVault Storage Persistence Design

## Purpose

This slice adds the first real HavenVault storage implementation. It creates the durable storage slot schema and repository layer, then wires `HavenVaultStorageService` to that repository for slot grant and capacity behavior.

The slice does not implement inventory movement, item serialization, menus, quick deposit, or admin commands. It deliberately lands the full slot table shape now so later item-storage work can use the same rows without another disruptive schema change.

## Scope

Included:

- `V2__storage_foundation.sql` migration.
- Storage slot repository backed by HavenCore's shared datasource.
- SQLite repository tests with SQL written for SQLite and MySQL/MariaDB compatibility.
- `StorageServiceImpl` support for:
  - `slots(UUID playerId)`
  - `setSlotCount(UUID playerId, int slots)`
  - `addSlots(UUID playerId, int amount)`
  - `removeSlots(UUID playerId, int amount, boolean force)`
  - `setSlotCapacity(UUID playerId, int slotIndex, Capacity capacity)`
- Service tests covering grant, resize, capacity, and removal safety behavior.

Excluded:

- `/vault admin storage ...` commands.
- `/storage` menu.
- `/deposit` and `/deposit all`.
- Item serialization, fingerprinting, or matching.
- Inventory movement.
- Backup export for storage rows.

Admin commands are the next PR after this one.

## HavenCore Database Integration

HavenVault continues to use HavenCore as the database owner:

- Resolve `HavenDataSource` through `HavenAPI`.
- Register migrations through `HavenDataSource.registerMigrations(...)`.
- Use `HavenDataSource.getDataSource()` for repositories.

HavenCore controls whether the physical backend is SQLite or MySQL/MariaDB. HavenVault must not add its own database selection or pool. MariaDB is treated as the MySQL-compatible path because HavenCore uses a MySQL JDBC URL for its non-SQLite backend.

## Schema

Add `havenvault-plugin/src/main/resources/db/havenvault/V2__storage_foundation.sql` and append it to `migrations.index` after `V1__foundation.sql`.

Create one table:

```sql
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
```

Notes:

- `player_id` is a UUID string for portability.
- `slot_index` is zero-based.
- `capacity_limit` is `NULL` when capacity is unlimited.
- `unlimited_capacity` is stored explicitly because it makes reads clear and avoids interpreting every `NULL` as unlimited if future nullable capacity semantics change.
- `item_blob` uses `LONGBLOB` so MySQL/MariaDB do not truncate unusually large item metadata. SQLite accepts the declared type and stores it with blob affinity.
- `item_fingerprint`, `item_blob`, and `quantity` are present now but item movement leaves them empty.
- Empty slot invariant: `item_fingerprint IS NULL`, `item_blob IS NULL`, and `quantity = 0`.
- Later item deposit code will store quantity separately from item identity so stack size does not affect matching.
- The `(player_id, slot_index)` primary key is enough for player slot lookups because `player_id` is the leading column. No separate index is needed in this PR.

## SQL Portability

Repository SQL must avoid backend-specific upsert syntax in this PR. The implementation should use explicit transactions and simple SQL that works on SQLite and MySQL/MariaDB:

- Use `SELECT`, `INSERT`, `UPDATE`, and `DELETE`.
- Avoid `INSERT ... ON CONFLICT`.
- Avoid `INSERT ... ON DUPLICATE KEY UPDATE`.
- Avoid `RETURNING`.
- Avoid SQLite-specific pragmas or functions.
- Avoid MySQL-specific functions.

Where an operation could be an upsert, do it as a transaction with read/insert/update steps.

Boolean values should be read with JDBC `getBoolean` and written with `setBoolean`. The schema uses `BOOLEAN`; SQLite stores this as an integer-compatible value and MySQL/MariaDB accept it as a tiny integer-compatible type.

## Repository Contract

Create a storage repository with a small internal domain model, for example:

```java
record StorageSlotRecord(
    UUID playerId,
    int slotIndex,
    Optional<String> itemFingerprint,
    long quantity,
    Capacity capacity
) {}
```

Core repository operations:

- `List<StorageSlotRecord> findSlots(UUID playerId)`
- `void setSlotCount(UUID playerId, int slotCount)`
- `void addSlots(UUID playerId, int amount)`
- `SlotRemovalResult removeSlots(UUID playerId, int amount, boolean force)`
- `void setSlotCapacity(UUID playerId, int slotIndex, Capacity capacity)`

Expected behavior:

- `setSlotCount` grows by inserting missing rows from current count up to requested count.
- `setSlotCount` shrinks from the highest slot indexes downward.
- Non-forced shrink/removal refuses if any affected slot is occupied.
- Forced shrink/removal deletes affected rows even if occupied.
- `addSlots` is a no-op for `0` and fails for negative amounts.
- `removeSlots` is a no-op for `0` and fails for negative amounts.
- `setSlotCapacity` fails if the slot does not exist.

Occupancy rule:

A slot is occupied if `quantity > 0` or `item_fingerprint IS NOT NULL` or `item_blob IS NOT NULL`.

This occupancy rule lands before item movement so future forced deletion safety is already in place.

## Service Behavior

`StorageServiceImpl` should become repository-backed while retaining explicit `VaultResult` failures for expected conditions.

Mapping:

- `slots(playerId)` returns repository records mapped to `StorageSlotView`.
- `setSlotCount(playerId, slots)` returns success for valid counts and `STORAGE_ERROR` for repository failures.
- `addSlots(playerId, amount)` returns success for valid additions and `STORAGE_ERROR` for repository failures.
- `removeSlots(playerId, amount, false)` returns `SLOT_OCCUPIED` when an affected slot contains data.
- `removeSlots(playerId, amount, true)` removes affected slots even if occupied.
- `setSlotCapacity(playerId, slotIndex, capacity)` returns `NO_SLOT` when the target slot does not exist.

Validation:

- Negative slot counts fail with `STORAGE_ERROR` and a clear message.
- Negative add/remove amounts fail with `STORAGE_ERROR` and a clear message.
- Slot indexes are zero-based.
- Capacity values continue to rely on `Capacity.limited(...)` validation for non-negative limits.

Use `VaultResult.success()` for successful void operations.

## Transaction Boundaries

Operations that create, delete, or inspect affected rows before deletion must use one connection and one transaction:

- `setSlotCount`
- `addSlots`
- `removeSlots`
- `setSlotCapacity` if it first checks existence and then updates

Repository methods should restore the original auto-commit state before returning or throwing.

If a transaction fails:

- Roll back.
- Throw `SQLException`.
- Let the service convert it to `VaultFailure.STORAGE_ERROR`.

## Item Columns Reserved For Later

This PR must not write non-empty `item_fingerprint`, `item_blob`, or positive `quantity` during normal service operations. Tests may seed occupied rows directly to verify removal safety.

Later storage item movement will add:

- Item serialization.
- Item fingerprinting.
- Blacklist enforcement.
- Exact-match deposit rules.
- Quantity changes.
- Empty-slot unlock when quantity reaches zero.

Those behaviors are intentionally deferred.

## Tests

Repository tests should use SQLite because it is available locally and mirrors HavenCore's default backend. The tests should avoid assuming SQLite-only SQL in production code.

Required tests:

- Migration/index includes `V2__storage_foundation.sql`.
- Schema can create storage rows.
- `setSlotCount` creates sequential empty slots.
- `setSlotCount` grows and shrinks rows.
- Non-forced shrink refuses occupied affected slots.
- Forced shrink removes occupied affected slots.
- `addSlots` appends from current max count.
- `removeSlots` removes highest slots first.
- `setSlotCapacity` stores limited and unlimited capacity.
- Missing slot capacity update maps to `NO_SLOT` at service level.
- Service returns `StorageSlotView` values with `Optional.empty()` fingerprint for empty slots.

SQL portability guard tests should scan repository SQL and migration text for disallowed backend-specific patterns:

- `ON CONFLICT`
- `ON DUPLICATE KEY`
- `RETURNING`
- `CREATE INDEX IF NOT EXISTS`

## Error Handling

Repository methods throw `SQLException` for database failures and domain-specific checked or runtime exceptions for expected storage constraints, such as occupied slot removal.

The service layer converts expected outcomes into `VaultResult`:

- `SLOT_OCCUPIED` for non-forced occupied removal.
- `NO_SLOT` for missing slot capacity updates.
- `STORAGE_ERROR` for SQL failures and invalid arguments.

No storage operation should partially resize a player's slots if validation fails.

## Documentation

README should remain current:

- Note that storage persistence is active.
- Note that storage admin commands are planned for the next PR.
- Keep the commands and permissions table accurate.

The command list should not imply `/storage` or `/deposit` are fully functional until menu and item movement are implemented.

## Open Follow-Up

The next PR should add admin storage slot commands:

- `/vault admin storage slots set <player> <amount>`
- `/vault admin storage slots add <player> <amount>`
- `/vault admin storage slots remove <player> <amount> [--force]`
- `/vault admin storage slotcap set <player> <slot> <amount|unlimited>`

That command PR should call the repository-backed `HavenVaultStorageService` added here.
