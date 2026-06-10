# HavenVault Storage Persistence Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add the first real HavenVault storage persistence layer and wire storage service slot/capacity behavior to HavenCore's shared datasource.

**Architecture:** Storage uses one portable SQL table with full future item columns, while this PR only implements slot grants and capacity updates. Repository methods own transactions and SQL details; `StorageServiceImpl` maps repository outcomes into `VaultResult` values. Admin commands, menus, item serialization, inventory movement, backups, and `/deposit` behavior remain deferred.

**Tech Stack:** Java 25, Gradle Kotlin DSL, Paper 26.1.2, HavenCore `HavenDataSource`, JDBC, SQLite test database, JUnit 5, AssertJ.

---

## File Structure

Create or modify these files:

- `havenvault-plugin/src/main/resources/db/havenvault/migrations.index`: append `V2__storage_foundation.sql`.
- `havenvault-plugin/src/main/resources/db/havenvault/V2__storage_foundation.sql`: create portable storage slot schema.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRecord.java`: internal immutable repository view of one storage slot.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageRepositoryException.java`: base runtime exception for expected repository domain failures.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/OccupiedStorageSlotsException.java`: thrown when non-forced slot removal would delete occupied rows.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotNotFoundException.java`: thrown when updating a missing slot.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRepository.java`: JDBC repository.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/StorageServiceImpl.java`: replace no-op behavior with repository-backed behavior while preserving default no-arg constructor for tests.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/HavenVaultPlugin.java`: instantiate `StorageSlotRepository` from HavenCore datasource and pass it to `StorageServiceImpl`.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/support/DriverManagerDataSource.java`: shared SQLite `DataSource` test utility.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRepositoryTest.java`: repository tests.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSqlPortabilityTest.java`: SQL portability guard tests.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/ServiceDefaultsTest.java`: update existing storage service default test expectations.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/StorageServiceImplTest.java`: service mapping tests with repository.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/SchemaVersionRepositoryTest.java`: reuse shared test datasource if needed.
- `README.md`: document active storage persistence and deferred admin commands.

---

### Task 1: Storage Migration Foundation

**Files:**
- Modify: `havenvault-plugin/src/main/resources/db/havenvault/migrations.index`
- Create: `havenvault-plugin/src/main/resources/db/havenvault/V2__storage_foundation.sql`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSqlPortabilityTest.java`

- [ ] **Step 1: Write the failing migration/index test**

Create `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSqlPortabilityTest.java`:

```java
package dev.invisiblespiders.havenvault.plugin.persistence.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class StorageSqlPortabilityTest {
    private static final Path STORAGE_MIGRATION =
        Path.of("src/main/resources/db/havenvault/V2__storage_foundation.sql");
    private static final Path MIGRATIONS_INDEX =
        Path.of("src/main/resources/db/havenvault/migrations.index");

    @Test
    void migrationIndexIncludesStorageFoundationAfterV1() throws IOException {
        assertThat(Files.readAllLines(MIGRATIONS_INDEX)).containsExactly(
            "V1__foundation.sql",
            "V2__storage_foundation.sql"
        );
    }

    @Test
    void storageMigrationCreatesPortableSlotTable() throws IOException {
        String sql = Files.readString(STORAGE_MIGRATION);

        assertThat(sql).contains(
            "CREATE TABLE IF NOT EXISTS havenvault_storage_slots",
            "player_id VARCHAR(36) NOT NULL",
            "slot_index INTEGER NOT NULL",
            "capacity_limit BIGINT NULL",
            "unlimited_capacity BOOLEAN NOT NULL DEFAULT FALSE",
            "item_fingerprint VARCHAR(128) NULL",
            "item_blob LONGBLOB NULL",
            "quantity BIGINT NOT NULL DEFAULT 0",
            "PRIMARY KEY (player_id, slot_index)"
        );
    }

    @Test
    void storageMigrationAvoidsBackendSpecificSql() throws IOException {
        String sql = Files.readString(STORAGE_MIGRATION).toUpperCase();

        assertThat(sql).doesNotContain(
            "ON CONFLICT",
            "ON DUPLICATE KEY",
            " RETURNING",
            "CREATE INDEX IF NOT EXISTS"
        );
    }
}
```

- [ ] **Step 2: Run the migration/index test and verify it fails**

Run:

```powershell
.\gradlew.bat -p . --no-daemon -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSqlPortabilityTest
```

Expected: FAIL because `V2__storage_foundation.sql` does not exist and `migrations.index` only lists V1.

- [ ] **Step 3: Add the storage migration**

Create `havenvault-plugin/src/main/resources/db/havenvault/V2__storage_foundation.sql`:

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

Update `havenvault-plugin/src/main/resources/db/havenvault/migrations.index` to exactly:

```text
V1__foundation.sql
V2__storage_foundation.sql
```

- [ ] **Step 4: Run the migration/index test and verify it passes**

Run:

```powershell
.\gradlew.bat -p . --no-daemon -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSqlPortabilityTest
```

Expected: PASS.

- [ ] **Step 5: Commit**

```powershell
git add havenvault-plugin/src/main/resources/db/havenvault/migrations.index havenvault-plugin/src/main/resources/db/havenvault/V2__storage_foundation.sql havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSqlPortabilityTest.java
git commit -m "feat: add storage slot migration"
```

---

### Task 2: Shared SQLite Test Support

**Files:**
- Create: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/support/DriverManagerDataSource.java`
- Modify: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/SchemaVersionRepositoryTest.java`

- [ ] **Step 1: Create shared test datasource**

Create `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/support/DriverManagerDataSource.java`:

```java
package dev.invisiblespiders.havenvault.plugin.persistence.support;

import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.logging.Logger;
import javax.sql.DataSource;

public record DriverManagerDataSource(String url) implements DataSource {
    @Override
    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url);
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return getConnection();
    }

    @Override
    public PrintWriter getLogWriter() {
        return DriverManager.getLogWriter();
    }

    @Override
    public void setLogWriter(PrintWriter out) {
        DriverManager.setLogWriter(out);
    }

    @Override
    public void setLoginTimeout(int seconds) {
        DriverManager.setLoginTimeout(seconds);
    }

    @Override
    public int getLoginTimeout() {
        return DriverManager.getLoginTimeout();
    }

    @Override
    public Logger getParentLogger() {
        return Logger.getGlobal();
    }

    @Override
    public <T> T unwrap(Class<T> iface) throws SQLException {
        if (iface.isInstance(this)) {
            return iface.cast(this);
        }
        throw new SQLException("Not a wrapper for " + iface.getName());
    }

    @Override
    public boolean isWrapperFor(Class<?> iface) {
        return iface.isInstance(this);
    }
}
```

- [ ] **Step 2: Replace private datasource in schema test**

Modify `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/SchemaVersionRepositoryTest.java`:

Remove these imports:

```java
import java.sql.DriverManager;
import javax.sql.DataSource;
```

Add this import:

```java
import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import javax.sql.DataSource;
```

Delete the private `DriverManagerDataSource` record at the bottom of the file. Keep the existing `DataSource` local variables.

- [ ] **Step 3: Run schema repository tests**

Run:

```powershell
.\gradlew.bat -p . --no-daemon -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.persistence.SchemaVersionRepositoryTest
```

Expected: PASS.

- [ ] **Step 4: Commit**

```powershell
git add havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/support/DriverManagerDataSource.java havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/SchemaVersionRepositoryTest.java
git commit -m "test: share sqlite datasource support"
```

---

### Task 3: Storage Repository Domain And Read Path

**Files:**
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRecord.java`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRepository.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRepositoryTest.java`

- [ ] **Step 1: Write failing repository read tests**

Create `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRepositoryTest.java`:

```java
package dev.invisiblespiders.havenvault.plugin.persistence.storage;

import static org.assertj.core.api.Assertions.assertThat;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StorageSlotRepositoryTest {
    private static final UUID PLAYER_ID =
        UUID.fromString("00000000-0000-0000-0000-000000000123");

    @TempDir
    private Path tempDir;

    private DataSource dataSource;
    private StorageSlotRepository repository;

    @BeforeEach
    void setUp() throws Exception {
        dataSource = new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve("storage.db"));
        applyStorageSchema(dataSource);
        repository = new StorageSlotRepository(dataSource);
    }

    @Test
    void findSlotsReturnsEmptyListWhenPlayerHasNoRows() throws Exception {
        assertThat(repository.findSlots(PLAYER_ID)).isEmpty();
    }

    @Test
    void findSlotsMapsEmptyLimitedAndUnlimitedRowsInSlotOrder() throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                INSERT INTO havenvault_storage_slots
                    (player_id, slot_index, capacity_limit, unlimited_capacity, quantity)
                VALUES
                    ('00000000-0000-0000-0000-000000000123', 1, NULL, TRUE, 0),
                    ('00000000-0000-0000-0000-000000000123', 0, 64, FALSE, 0)
                """);
        }

        List<StorageSlotRecord> slots = repository.findSlots(PLAYER_ID);

        assertThat(slots).extracting(StorageSlotRecord::slotIndex).containsExactly(0, 1);
        assertThat(slots.get(0).capacity()).isEqualTo(Capacity.limited(64));
        assertThat(slots.get(0).itemFingerprint()).isEmpty();
        assertThat(slots.get(0).quantity()).isZero();
        assertThat(slots.get(1).capacity()).isEqualTo(Capacity.unlimited());
    }

    private static void applyStorageSchema(DataSource dataSource) throws Exception {
        String sql = Files.readString(
            Path.of("src/main/resources/db/havenvault/V2__storage_foundation.sql")
        );
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }
}
```

- [ ] **Step 2: Run repository read tests and verify they fail**

Run:

```powershell
.\gradlew.bat -p . --no-daemon -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRepositoryTest
```

Expected: FAIL because `StorageSlotRepository` and `StorageSlotRecord` do not exist.

- [ ] **Step 3: Create repository domain record**

Create `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRecord.java`:

```java
package dev.invisiblespiders.havenvault.plugin.persistence.storage;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record StorageSlotRecord(
    UUID playerId,
    int slotIndex,
    Optional<String> itemFingerprint,
    long quantity,
    Capacity capacity
) {
    public StorageSlotRecord {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(itemFingerprint, "itemFingerprint");
        Objects.requireNonNull(capacity, "capacity");
    }
}
```

- [ ] **Step 4: Create repository read implementation**

Create `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRepository.java`:

```java
package dev.invisiblespiders.havenvault.plugin.persistence.storage;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;

public final class StorageSlotRepository {
    private static final String FIND_SLOTS = """
        SELECT player_id, slot_index, item_fingerprint, quantity, capacity_limit, unlimited_capacity
        FROM havenvault_storage_slots
        WHERE player_id = ?
        ORDER BY slot_index
        """;

    private final DataSource dataSource;

    public StorageSlotRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public List<StorageSlotRecord> findSlots(UUID playerId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(FIND_SLOTS)) {
            statement.setString(1, playerId.toString());
            try (ResultSet result = statement.executeQuery()) {
                List<StorageSlotRecord> slots = new ArrayList<>();
                while (result.next()) {
                    slots.add(mapSlot(result));
                }
                return List.copyOf(slots);
            }
        }
    }

    private static StorageSlotRecord mapSlot(ResultSet result) throws SQLException {
        Long capacityLimit = nullableLong(result, "capacity_limit");
        Capacity capacity = result.getBoolean("unlimited_capacity")
            ? Capacity.unlimited()
            : Capacity.limited(capacityLimit == null ? 0 : capacityLimit);
        return new StorageSlotRecord(
            UUID.fromString(result.getString("player_id")),
            result.getInt("slot_index"),
            Optional.ofNullable(result.getString("item_fingerprint")),
            result.getLong("quantity"),
            capacity
        );
    }

    private static Long nullableLong(ResultSet result, String column) throws SQLException {
        long value = result.getLong(column);
        return result.wasNull() ? null : value;
    }
}
```

- [ ] **Step 5: Run repository read tests and verify they pass**

Run:

```powershell
.\gradlew.bat -p . --no-daemon -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRepositoryTest
```

Expected: PASS.

- [ ] **Step 6: Commit**

```powershell
git add havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRecord.java havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRepository.java havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRepositoryTest.java
git commit -m "feat: add storage slot repository read path"
```

---

### Task 4: Storage Repository Slot Growth And Forced Removal

**Files:**
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRepository.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRepositoryTest.java`

- [ ] **Step 1: Add failing slot growth and forced-removal tests**

Append these tests to `StorageSlotRepositoryTest`:

```java
    @Test
    void setSlotCountCreatesSequentialEmptySlots() throws Exception {
        repository.setSlotCount(PLAYER_ID, 3);

        List<StorageSlotRecord> slots = repository.findSlots(PLAYER_ID);

        assertThat(slots).extracting(StorageSlotRecord::slotIndex).containsExactly(0, 1, 2);
        assertThat(slots).allSatisfy(slot -> {
            assertThat(slot.itemFingerprint()).isEmpty();
            assertThat(slot.quantity()).isZero();
            assertThat(slot.capacity()).isEqualTo(Capacity.unlimited());
        });
    }

    @Test
    @Test
    void addSlotsAppendsAfterExistingSlots() throws Exception {
        repository.setSlotCount(PLAYER_ID, 2);

        repository.addSlots(PLAYER_ID, 2);

        assertThat(repository.findSlots(PLAYER_ID))
            .extracting(StorageSlotRecord::slotIndex)
            .containsExactly(0, 1, 2, 3);
    }

    @Test
    void forcedRemoveSlotsDeletesHighestSlots() throws Exception {
        repository.setSlotCount(PLAYER_ID, 4);

        repository.removeSlots(PLAYER_ID, 2, true);

        assertThat(repository.findSlots(PLAYER_ID))
            .extracting(StorageSlotRecord::slotIndex)
            .containsExactly(0, 1);
    }
```

- [ ] **Step 2: Run mutation tests and verify they fail**

Run:

```powershell
.\gradlew.bat -p . --no-daemon -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRepositoryTest
```

Expected: FAIL because mutation methods do not exist.

- [ ] **Step 3: Add repository mutation SQL constants**

Add these constants inside `StorageSlotRepository`:

```java
    private static final String COUNT_SLOTS = """
        SELECT COUNT(*)
        FROM havenvault_storage_slots
        WHERE player_id = ?
        """;
    private static final String INSERT_EMPTY_SLOT = """
        INSERT INTO havenvault_storage_slots
            (player_id, slot_index, capacity_limit, unlimited_capacity, item_fingerprint, item_blob, quantity)
        VALUES (?, ?, NULL, ?, NULL, NULL, 0)
        """;
    private static final String DELETE_FROM_SLOT_INDEX = """
        DELETE FROM havenvault_storage_slots
        WHERE player_id = ? AND slot_index >= ?
        """;
```

- [ ] **Step 4: Add transaction helper methods**

Add these methods inside `StorageSlotRepository`:

```java
    private interface SqlWork<T> {
        T execute(Connection connection) throws SQLException;
    }

    private <T> T inTransaction(SqlWork<T> work) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                T result = work.execute(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(originalAutoCommit);
            }
        }
    }

    private static int countSlots(Connection connection, UUID playerId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(COUNT_SLOTS)) {
            statement.setString(1, playerId.toString());
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getInt(1) : 0;
            }
        }
    }

    private static void insertEmptySlot(Connection connection, UUID playerId, int slotIndex)
        throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT_EMPTY_SLOT)) {
            statement.setString(1, playerId.toString());
            statement.setInt(2, slotIndex);
            statement.setBoolean(3, true);
            statement.executeUpdate();
        }
    }

    private static void deleteFromSlotIndex(Connection connection, UUID playerId, int firstSlotIndex)
        throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(DELETE_FROM_SLOT_INDEX)) {
            statement.setString(1, playerId.toString());
            statement.setInt(2, firstSlotIndex);
            statement.executeUpdate();
        }
    }
```

- [ ] **Step 5: Add mutation methods**

Add these public methods inside `StorageSlotRepository`:

```java
    public void setSlotCount(UUID playerId, int slotCount) throws SQLException {
        if (slotCount < 0) {
            throw new IllegalArgumentException("slotCount must be non-negative");
        }
        inTransaction(connection -> {
            int current = countSlots(connection, playerId);
            if (slotCount > current) {
                for (int slotIndex = current; slotIndex < slotCount; slotIndex++) {
                    insertEmptySlot(connection, playerId, slotIndex);
                }
            } else if (slotCount < current) {
                throw new IllegalStateException("Slot removal is added with occupied-slot safety in Task 5.");
            }
            return null;
        });
    }

    public void addSlots(UUID playerId, int amount) throws SQLException {
        if (amount < 0) {
            throw new IllegalArgumentException("amount must be non-negative");
        }
        inTransaction(connection -> {
            int current = countSlots(connection, playerId);
            for (int offset = 0; offset < amount; offset++) {
                insertEmptySlot(connection, playerId, current + offset);
            }
            return null;
        });
    }

    public void removeSlots(UUID playerId, int amount, boolean force) throws SQLException {
        if (amount < 0) {
            throw new IllegalArgumentException("amount must be non-negative");
        }
        inTransaction(connection -> {
            int current = countSlots(connection, playerId);
            int firstSlotIndex = Math.max(0, current - amount);
            if (!force) {
                throw new IllegalStateException("Non-forced slot removal is added with occupied-slot safety in Task 5.");
            }
            deleteFromSlotIndex(connection, playerId, firstSlotIndex);
            return null;
        });
    }
```

This task allows growth and explicit forced removal only. Non-forced shrinking/removal is added in Task 5 with occupied-slot checks before the service layer is wired to these methods.

- [ ] **Step 6: Run mutation tests and verify they pass**

Run:

```powershell
.\gradlew.bat -p . --no-daemon -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRepositoryTest
```

Expected: PASS.

- [ ] **Step 7: Commit**

```powershell
git add havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRepository.java havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRepositoryTest.java
git commit -m "feat: add storage slot count mutations"
```

---

### Task 5: Occupied Slot Removal Safety

**Files:**
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageRepositoryException.java`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/OccupiedStorageSlotsException.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRepository.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRepositoryTest.java`

- [ ] **Step 1: Add failing occupied removal tests**

Append these helper methods and tests to `StorageSlotRepositoryTest`:

```java
    @Test
    void nonForcedSetSlotCountRefusesOccupiedAffectedSlots() throws Exception {
        repository.setSlotCount(PLAYER_ID, 3);
        occupySlot(PLAYER_ID, 2);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> repository.setSlotCount(PLAYER_ID, 1))
            .isInstanceOf(OccupiedStorageSlotsException.class)
            .hasMessageContaining("occupied");

        assertThat(repository.findSlots(PLAYER_ID))
            .extracting(StorageSlotRecord::slotIndex)
            .containsExactly(0, 1, 2);
    }

    @Test
    void forcedSetSlotCountRemovesOccupiedAffectedSlots() throws Exception {
        repository.setSlotCount(PLAYER_ID, 3);
        occupySlot(PLAYER_ID, 2);

        repository.setSlotCount(PLAYER_ID, 1, true);

        assertThat(repository.findSlots(PLAYER_ID))
            .extracting(StorageSlotRecord::slotIndex)
            .containsExactly(0);
    }

    @Test
    void nonForcedRemoveSlotsRefusesOccupiedAffectedSlots() throws Exception {
        repository.setSlotCount(PLAYER_ID, 4);
        occupySlot(PLAYER_ID, 3);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> repository.removeSlots(PLAYER_ID, 2, false))
            .isInstanceOf(OccupiedStorageSlotsException.class);

        assertThat(repository.findSlots(PLAYER_ID))
            .extracting(StorageSlotRecord::slotIndex)
            .containsExactly(0, 1, 2, 3);
    }

    private void occupySlot(UUID playerId, int slotIndex) throws Exception {
        try (Connection connection = dataSource.getConnection();
             java.sql.PreparedStatement statement = connection.prepareStatement("""
                 UPDATE havenvault_storage_slots
                 SET item_fingerprint = ?, item_blob = ?, quantity = ?
                 WHERE player_id = ? AND slot_index = ?
                 """)) {
            statement.setString(1, "fingerprint:" + slotIndex);
            statement.setBytes(2, new byte[] {1, 2, 3});
            statement.setLong(3, 5);
            statement.setString(4, playerId.toString());
            statement.setInt(5, slotIndex);
            statement.executeUpdate();
        }
    }
```

- [ ] **Step 2: Run occupied removal tests and verify they fail**

Run:

```powershell
.\gradlew.bat -p . --no-daemon -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRepositoryTest
```

Expected: FAIL because `OccupiedStorageSlotsException` and forced `setSlotCount` overload do not exist.

- [ ] **Step 3: Add repository exception classes**

Create `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageRepositoryException.java`:

```java
package dev.invisiblespiders.havenvault.plugin.persistence.storage;

public class StorageRepositoryException extends RuntimeException {
    public StorageRepositoryException(String message) {
        super(message);
    }
}
```

Create `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/OccupiedStorageSlotsException.java`:

```java
package dev.invisiblespiders.havenvault.plugin.persistence.storage;

public final class OccupiedStorageSlotsException extends StorageRepositoryException {
    public OccupiedStorageSlotsException(int firstSlotIndex) {
        super("Cannot remove occupied storage slots at or above slot " + firstSlotIndex + ".");
    }
}
```

- [ ] **Step 4: Add occupied slot SQL and force-aware mutation**

Add this constant inside `StorageSlotRepository`:

```java
    private static final String COUNT_OCCUPIED_AT_OR_ABOVE = """
        SELECT COUNT(*)
        FROM havenvault_storage_slots
        WHERE player_id = ?
          AND slot_index >= ?
          AND (quantity > 0 OR item_fingerprint IS NOT NULL OR item_blob IS NOT NULL)
        """;
```

Add this helper:

```java
    private static boolean hasOccupiedSlotsAtOrAbove(
        Connection connection,
        UUID playerId,
        int firstSlotIndex
    ) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(COUNT_OCCUPIED_AT_OR_ABOVE)) {
            statement.setString(1, playerId.toString());
            statement.setInt(2, firstSlotIndex);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() && result.getInt(1) > 0;
            }
        }
    }
```

Replace the existing `setSlotCount(UUID playerId, int slotCount)` body with:

```java
    public void setSlotCount(UUID playerId, int slotCount) throws SQLException {
        setSlotCount(playerId, slotCount, false);
    }

    public void setSlotCount(UUID playerId, int slotCount, boolean force) throws SQLException {
        if (slotCount < 0) {
            throw new IllegalArgumentException("slotCount must be non-negative");
        }
        inTransaction(connection -> {
            int current = countSlots(connection, playerId);
            if (slotCount > current) {
                for (int slotIndex = current; slotIndex < slotCount; slotIndex++) {
                    insertEmptySlot(connection, playerId, slotIndex);
                }
            } else if (slotCount < current) {
                if (!force && hasOccupiedSlotsAtOrAbove(connection, playerId, slotCount)) {
                    throw new OccupiedStorageSlotsException(slotCount);
                }
                deleteFromSlotIndex(connection, playerId, slotCount);
            }
            return null;
        });
    }
```

Update `removeSlots` to:

```java
    public void removeSlots(UUID playerId, int amount, boolean force) throws SQLException {
        if (amount < 0) {
            throw new IllegalArgumentException("amount must be non-negative");
        }
        inTransaction(connection -> {
            int current = countSlots(connection, playerId);
            int firstSlotIndex = Math.max(0, current - amount);
            if (!force && hasOccupiedSlotsAtOrAbove(connection, playerId, firstSlotIndex)) {
                throw new OccupiedStorageSlotsException(firstSlotIndex);
            }
            deleteFromSlotIndex(connection, playerId, firstSlotIndex);
            return null;
        });
    }
```

- [ ] **Step 5: Run occupied removal tests and verify they pass**

Run:

```powershell
.\gradlew.bat -p . --no-daemon -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRepositoryTest
```

Expected: PASS.

- [ ] **Step 6: Commit**

```powershell
git add havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRepositoryTest.java
git commit -m "feat: protect occupied storage slot removal"
```

---

### Task 6: Storage Repository Capacity Updates

**Files:**
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotNotFoundException.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRepository.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRepositoryTest.java`

- [ ] **Step 1: Add failing capacity update tests**

Append these tests to `StorageSlotRepositoryTest`:

```java
    @Test
    void setSlotCapacityStoresLimitedAndUnlimitedValues() throws Exception {
        repository.setSlotCount(PLAYER_ID, 2);

        repository.setSlotCapacity(PLAYER_ID, 0, Capacity.limited(500));
        repository.setSlotCapacity(PLAYER_ID, 1, Capacity.unlimited());

        List<StorageSlotRecord> slots = repository.findSlots(PLAYER_ID);

        assertThat(slots.get(0).capacity()).isEqualTo(Capacity.limited(500));
        assertThat(slots.get(1).capacity()).isEqualTo(Capacity.unlimited());
    }

    @Test
    void setSlotCapacityFailsForMissingSlot() {
        org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> repository.setSlotCapacity(PLAYER_ID, 3, Capacity.limited(10))
        )
            .isInstanceOf(StorageSlotNotFoundException.class)
            .hasMessageContaining("slot 3");
    }
```

- [ ] **Step 2: Run capacity tests and verify they fail**

Run:

```powershell
.\gradlew.bat -p . --no-daemon -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRepositoryTest
```

Expected: FAIL because `StorageSlotNotFoundException` and `setSlotCapacity` do not exist.

- [ ] **Step 3: Add missing slot exception**

Create `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotNotFoundException.java`:

```java
package dev.invisiblespiders.havenvault.plugin.persistence.storage;

public final class StorageSlotNotFoundException extends StorageRepositoryException {
    public StorageSlotNotFoundException(int slotIndex) {
        super("Storage slot " + slotIndex + " does not exist.");
    }
}
```

- [ ] **Step 4: Add capacity update SQL and method**

Add this constant inside `StorageSlotRepository`:

```java
    private static final String UPDATE_CAPACITY = """
        UPDATE havenvault_storage_slots
        SET capacity_limit = ?, unlimited_capacity = ?, updated_at = CURRENT_TIMESTAMP
        WHERE player_id = ? AND slot_index = ?
        """;
```

Add this method inside `StorageSlotRepository`:

```java
    public void setSlotCapacity(UUID playerId, int slotIndex, Capacity capacity) throws SQLException {
        if (slotIndex < 0) {
            throw new IllegalArgumentException("slotIndex must be non-negative");
        }
        inTransaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(UPDATE_CAPACITY)) {
                if (capacity.isUnlimited()) {
                    statement.setNull(1, java.sql.Types.BIGINT);
                    statement.setBoolean(2, true);
                } else {
                    statement.setLong(1, capacity.limit().orElseThrow());
                    statement.setBoolean(2, false);
                }
                statement.setString(3, playerId.toString());
                statement.setInt(4, slotIndex);
                int updated = statement.executeUpdate();
                if (updated == 0) {
                    throw new StorageSlotNotFoundException(slotIndex);
                }
            }
            return null;
        });
    }
```

- [ ] **Step 5: Run repository tests and verify they pass**

Run:

```powershell
.\gradlew.bat -p . --no-daemon -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRepositoryTest
```

Expected: PASS.

- [ ] **Step 6: Commit**

```powershell
git add havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/storage havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/storage/StorageSlotRepositoryTest.java
git commit -m "feat: add storage slot capacity updates"
```

---

### Task 7: Repository-Backed Storage Service

**Files:**
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/StorageServiceImpl.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/ServiceDefaultsTest.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/StorageServiceImplTest.java`

- [ ] **Step 1: Update default no-repository test expectations**

Modify the storage test in `ServiceDefaultsTest` so it keeps the no-arg constructor fallback behavior:

```java
    @Test
    void storageServiceWithoutRepositoryReturnsEmptySlotsAndPersistenceFailures() {
        StorageServiceImpl service = new StorageServiceImpl();

        assertThat(service.slots(PLAYER_ID)).isEmpty();
        assertStorageFailure(service.setSlotCount(PLAYER_ID, 3));
        assertStorageFailure(service.addSlots(PLAYER_ID, 1));
        assertStorageFailure(service.removeSlots(PLAYER_ID, 1, false));
        assertStorageFailure(service.setSlotCapacity(PLAYER_ID, 0, Capacity.limited(64)));
    }
```

- [ ] **Step 2: Add failing repository-backed service tests**

Create `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/StorageServiceImplTest.java`:

```java
package dev.invisiblespiders.havenvault.plugin.service;

import static org.assertj.core.api.Assertions.assertThat;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import dev.invisiblespiders.havenvault.api.model.StorageSlotView;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StorageServiceImplTest {
    private static final UUID PLAYER_ID =
        UUID.fromString("00000000-0000-0000-0000-000000000456");

    @TempDir
    private Path tempDir;

    private DataSource dataSource;
    private StorageServiceImpl service;

    @BeforeEach
    void setUp() throws Exception {
        dataSource = new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve("service.db"));
        applyStorageSchema(dataSource);
        service = new StorageServiceImpl(new StorageSlotRepository(dataSource));
    }

    @Test
    void setSlotCountCreatesReadableStorageSlotViews() {
        VaultResult<Void> result = service.setSlotCount(PLAYER_ID, 2);

        assertThat(result.succeeded()).isTrue();
        List<StorageSlotView> slots = service.slots(PLAYER_ID);
        assertThat(slots).extracting(StorageSlotView::slotIndex).containsExactly(0, 1);
        assertThat(slots).allSatisfy(slot -> {
            assertThat(slot.playerId()).isEqualTo(PLAYER_ID);
            assertThat(slot.itemFingerprint()).isEmpty();
            assertThat(slot.quantity()).isZero();
            assertThat(slot.capacity()).isEqualTo(Capacity.unlimited());
        });
    }

    @Test
    void setSlotCapacityMapsMissingSlotToNoSlotFailure() {
        VaultResult<Void> result = service.setSlotCapacity(PLAYER_ID, 99, Capacity.limited(10));

        assertThat(result.succeeded()).isFalse();
        assertThat(result.failure()).contains(VaultFailure.NO_SLOT);
    }

    @Test
    void nonForcedRemoveMapsOccupiedSlotToSlotOccupiedFailure() throws Exception {
        service.setSlotCount(PLAYER_ID, 2);
        occupySlot(PLAYER_ID, 1);

        VaultResult<Void> result = service.removeSlots(PLAYER_ID, 1, false);

        assertThat(result.succeeded()).isFalse();
        assertThat(result.failure()).contains(VaultFailure.SLOT_OCCUPIED);
    }

    @Test
    void forcedRemoveDeletesOccupiedSlots() throws Exception {
        service.setSlotCount(PLAYER_ID, 2);
        occupySlot(PLAYER_ID, 1);

        VaultResult<Void> result = service.removeSlots(PLAYER_ID, 1, true);

        assertThat(result.succeeded()).isTrue();
        assertThat(service.slots(PLAYER_ID)).extracting(StorageSlotView::slotIndex).containsExactly(0);
    }

    private static void applyStorageSchema(DataSource dataSource) throws Exception {
        String sql = Files.readString(
            Path.of("src/main/resources/db/havenvault/V2__storage_foundation.sql")
        );
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private void occupySlot(UUID playerId, int slotIndex) throws Exception {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                 UPDATE havenvault_storage_slots
                 SET item_fingerprint = ?, item_blob = ?, quantity = ?
                 WHERE player_id = ? AND slot_index = ?
                 """)) {
            statement.setString(1, "fingerprint:" + slotIndex);
            statement.setBytes(2, new byte[] {1});
            statement.setLong(3, 1);
            statement.setString(4, playerId.toString());
            statement.setInt(5, slotIndex);
            statement.executeUpdate();
        }
    }
}
```

- [ ] **Step 3: Run storage service tests and verify they fail**

Run:

```powershell
.\gradlew.bat -p . --no-daemon -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.service.ServiceDefaultsTest --tests dev.invisiblespiders.havenvault.plugin.service.StorageServiceImplTest
```

Expected: FAIL because `StorageServiceImpl` has no repository constructor and still returns no-op failures.

- [ ] **Step 4: Replace storage service implementation**

Replace `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/StorageServiceImpl.java` with:

```java
package dev.invisiblespiders.havenvault.plugin.service;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import dev.invisiblespiders.havenvault.api.model.StorageSlotView;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.persistence.storage.OccupiedStorageSlotsException;
import dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotNotFoundException;
import dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRepository;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

public final class StorageServiceImpl implements HavenVaultStorageService {
    private static final String STORAGE_NOT_INITIALIZED =
        "Storage persistence is not initialized.";

    private final StorageSlotRepository repository;

    public StorageServiceImpl() {
        this.repository = null;
    }

    public StorageServiceImpl(StorageSlotRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<StorageSlotView> slots(UUID playerId) {
        if (repository == null) {
            return List.of();
        }
        try {
            return repository.findSlots(playerId).stream()
                .map(StorageServiceImpl::toView)
                .toList();
        } catch (SQLException exception) {
            return List.of();
        }
    }

    @Override
    public VaultResult<Void> setSlotCount(UUID playerId, int slots) {
        if (repository == null) {
            return notInitialized();
        }
        try {
            repository.setSlotCount(playerId, slots);
            return VaultResult.success();
        } catch (IllegalArgumentException | SQLException exception) {
            return storageError(exception.getMessage());
        } catch (OccupiedStorageSlotsException exception) {
            return VaultResult.failure(VaultFailure.SLOT_OCCUPIED, exception.getMessage());
        }
    }

    @Override
    public VaultResult<Void> addSlots(UUID playerId, int amount) {
        if (repository == null) {
            return notInitialized();
        }
        try {
            repository.addSlots(playerId, amount);
            return VaultResult.success();
        } catch (IllegalArgumentException | SQLException exception) {
            return storageError(exception.getMessage());
        }
    }

    @Override
    public VaultResult<Void> removeSlots(UUID playerId, int amount, boolean force) {
        if (repository == null) {
            return notInitialized();
        }
        try {
            repository.removeSlots(playerId, amount, force);
            return VaultResult.success();
        } catch (OccupiedStorageSlotsException exception) {
            return VaultResult.failure(VaultFailure.SLOT_OCCUPIED, exception.getMessage());
        } catch (IllegalArgumentException | SQLException exception) {
            return storageError(exception.getMessage());
        }
    }

    @Override
    public VaultResult<Void> setSlotCapacity(UUID playerId, int slotIndex, Capacity capacity) {
        if (repository == null) {
            return notInitialized();
        }
        try {
            repository.setSlotCapacity(playerId, slotIndex, capacity);
            return VaultResult.success();
        } catch (StorageSlotNotFoundException exception) {
            return VaultResult.failure(VaultFailure.NO_SLOT, exception.getMessage());
        } catch (IllegalArgumentException | SQLException exception) {
            return storageError(exception.getMessage());
        }
    }

    private static StorageSlotView toView(StorageSlotRecord record) {
        return new StorageSlotView(
            record.playerId(),
            record.slotIndex(),
            record.itemFingerprint(),
            record.quantity(),
            record.capacity()
        );
    }

    private static VaultResult<Void> notInitialized() {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, STORAGE_NOT_INITIALIZED);
    }

    private static VaultResult<Void> storageError(String message) {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, message);
    }
}
```

- [ ] **Step 5: Run service tests and verify they pass**

Run:

```powershell
.\gradlew.bat -p . --no-daemon -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.service.ServiceDefaultsTest --tests dev.invisiblespiders.havenvault.plugin.service.StorageServiceImplTest
```

Expected: PASS.

- [ ] **Step 6: Commit**

```powershell
git add havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/StorageServiceImpl.java havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/ServiceDefaultsTest.java havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/StorageServiceImplTest.java
git commit -m "feat: back storage service with repository"
```

---

### Task 8: Plugin Bootstrap Wires Storage Repository

**Files:**
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/HavenVaultPlugin.java`
- Test: existing build and artifact verification

- [ ] **Step 1: Modify plugin bootstrap to use HavenCore datasource for storage**

Modify `HavenVaultPlugin.onEnable()` after migration succeeds.

Replace:

```java
            HavenDataSource havenDataSource = HavenAPI.get(HavenDataSource.class);
            HavenVaultMigrations.register(havenDataSource, this);
```

with:

```java
            HavenDataSource havenDataSource = HavenAPI.get(HavenDataSource.class);
            HavenVaultMigrations.register(havenDataSource, this);
            storageRepository = new StorageSlotRepository(havenDataSource.getDataSource());
```

Add a field:

```java
    private StorageSlotRepository storageRepository;
```

Add import:

```java
import dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRepository;
```

Replace storage service registration:

```java
            new StorageServiceImpl(),
```

with:

```java
            new StorageServiceImpl(storageRepository),
```

- [ ] **Step 2: Run plugin build**

Run:

```powershell
.\gradlew.bat -p . --no-daemon -PuseMavenLocal=true :havenvault-plugin:build
```

Expected: PASS.

- [ ] **Step 3: Commit**

```powershell
git add havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/HavenVaultPlugin.java
git commit -m "feat: wire storage repository into plugin"
```

---

### Task 9: README Storage Persistence Update

**Files:**
- Modify: `README.md`

- [ ] **Step 1: Update README runtime description**

Modify the runtime paragraph in `README.md` from:

```markdown
HavenVault is a Paper plugin that depends on HavenCore. The plugin descriptor currently declares the command and permission surface for storage, bank, armory, deposit, and backup administration while the runtime implementation remains intentionally minimal.
```

to:

```markdown
HavenVault is a Paper plugin that depends on HavenCore. The current runtime registers HavenVault API services and persists storage slot grants/capacity through HavenCore's shared datasource. Player-facing menus, quick deposit, item movement, and admin storage commands are still planned follow-up work.
```

Add this section after the Build section:

```markdown
## Storage Status

Storage persistence is active for slot grants and per-slot capacity. Storage rows already reserve item fingerprint, item blob, and quantity columns for the upcoming item deposit/withdraw work, but this version does not move player inventory items yet.

Admin storage commands are planned for the next PR. Until those commands land, storage slot data is only available through the internal service/repository layer.
```

- [ ] **Step 2: Run README documentation test**

Run:

```powershell
.\gradlew.bat -p . --no-daemon -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.PluginDescriptorTest
```

Expected: PASS.

- [ ] **Step 3: Commit**

```powershell
git add README.md
git commit -m "docs: document storage persistence status"
```

---

### Task 10: Final Verification And PR

**Files:**
- Modify: no source changes expected.

- [ ] **Step 1: Run full verification**

Run:

```powershell
.\gradlew.bat -p . --no-daemon -PuseMavenLocal=true clean build
git diff --check
git status --short --branch
```

Expected:

- Gradle build passes.
- Whitespace check has no errors.
- Worktree is clean after commits.

- [ ] **Step 2: Push branch**

Run:

```powershell
git push -u origin codex/havenvault-storage-persistence
```

- [ ] **Step 3: Open PR**

Open a PR against `codex/havenvault-foundation-plan` if that remains the active stacked base. If the foundation stack has been merged to `main`, open against `main`.

Suggested title:

```text
Add storage persistence foundation
```

Suggested body:

```markdown
## Summary
- add portable storage slot schema and migration index entry
- add repository-backed storage slot grant/capacity behavior
- wire storage service to HavenCore's shared datasource

## Deferred
- admin storage commands
- storage menu and quick deposit
- item serialization/fingerprinting and inventory movement

## Tests
- .\gradlew.bat -p . --no-daemon -PuseMavenLocal=true clean build
- git diff --check
```

- [ ] **Step 4: Watch PR checks**

Run:

```powershell
gh pr checks <pr-number> --repo InvisibleSpiders/HavenVault --watch --interval 10
```

Expected: `build` passes.

---

## Self-Review Notes

Spec coverage:

- Storage schema and V2 migration are covered by Task 1.
- Shared SQLite repository testing support is covered by Task 2.
- Repository read path is covered by Task 3.
- Slot count mutations are covered by Task 4.
- Occupied removal safety is covered by Task 5.
- Capacity updates are covered by Task 6.
- Service behavior is covered by Task 7.
- HavenCore datasource wiring is covered by Task 8.
- README update is covered by Task 9.
- Final verification and PR are covered by Task 10.

Intentional deferrals:

- Admin storage commands are deferred to the next PR.
- Menus, `/deposit`, item serialization, fingerprinting, inventory movement, and backups are deferred.

Portability guard:

- SQL portability tests explicitly reject `ON CONFLICT`, `ON DUPLICATE KEY`, `RETURNING`, and `CREATE INDEX IF NOT EXISTS` in the storage migration.

Type consistency:

- Repository domain uses `StorageSlotRecord`.
- Public API still exposes `StorageSlotView`.
- Successful void service operations use `VaultResult.success()`.
