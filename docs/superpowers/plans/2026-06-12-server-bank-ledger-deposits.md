# Server Bank Ledger And Deposits Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the first server-bank slice: internal ledger persistence, player donations, admin balance adjustments, configurable messages, backup export, and plugin wiring.

**Architecture:** Add a focused `serverbank` package beside the existing bank code. Persistence owns ledger balance and transaction history; a small service coordinates economy wallet movement and repository writes; commands remain thin and configurable through `messages.yml`. This phase deliberately stops before milestones, voting, event actions, dialogs, reward queues, and rerolls.

**Tech Stack:** Java 21, Paper API, HavenCore `HavenEconomyService`, Bukkit commands, SQLite-compatible SQL migrations, JUnit 5, AssertJ, Mockito, Gson backup export.

---

## Scope Boundary

This plan implements the first PR-sized server-bank phase from `docs/superpowers/specs/2026-06-12-server-bank-design.md`.

Included:

- server-bank ledger balance
- server-bank transaction records
- player donations into the ledger
- admin balance add/remove commands
- `/serverbank balance`
- `/serverbank deposit <amount>`
- `/vault admin serverbank balance|add|remove`
- configurable messages
- backup export for server-bank state
- tests for repository, service, backup, and command-facing parsing behavior

Deferred to later plans:

- milestone interest bonuses
- player and admin dialogs
- deposit-history refund dialog
- vote creation and ballots
- event actions
- queued rewards
- reroll voting
- PlaceholderAPI-specific UI coverage beyond using the existing `Messages` path

## File Structure

Create:

- `havenvault-plugin/src/main/resources/db/havenvault/V5__server_bank_foundation.sql`: server-bank ledger and transaction schema.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank/ServerBankTransactionType.java`: transaction type enum.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank/ServerBankBalanceRecord.java`: immutable ledger balance record.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank/ServerBankTransactionRecord.java`: immutable transaction record.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank/ServerBankRepository.java`: persistence operations.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/ServerBankService.java`: service facade used by commands and future UI.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/command/ServerBankCommand.java`: player command.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/backup/ServerBankBackupSystem.java`: backup export.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank/ServerBankRepositoryTest.java`: repository tests.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/ServerBankServiceTest.java`: service/economy tests.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/backup/ServerBankBackupSystemTest.java`: backup tests.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/command/ServerBankCommandTest.java`: command helper behavior tests.

Modify:

- `havenvault-plugin/src/main/resources/db/havenvault/migrations.index`: register V5.
- `havenvault-plugin/src/main/resources/plugin.yml`: add `/serverbank` command and permission nodes.
- `havenvault-plugin/src/main/resources/messages.yml`: add server-bank messages and admin messages.
- `havenvault-plugin/src/main/resources/config.yml`: add `server-bank.enabled`.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/HavenVaultPlugin.java`: construct repository/service, register command, add backup system.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/command/VaultCommand.java`: add admin server-bank subcommands and tab completion.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/PluginDescriptorTest.java`: assert command/permission descriptor additions if the existing test covers descriptors.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/ConfigMergeTest.java`: assert new config/message defaults if the existing test covers default merges.
- `README.md`: document `/serverbank` and server-bank permissions because `PluginDescriptorTest` checks command documentation.

---

### Task 1: Add Server-Bank Schema And Repository

**Files:**

- Create: `havenvault-plugin/src/main/resources/db/havenvault/V5__server_bank_foundation.sql`
- Modify: `havenvault-plugin/src/main/resources/db/havenvault/migrations.index`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank/ServerBankTransactionType.java`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank/ServerBankBalanceRecord.java`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank/ServerBankTransactionRecord.java`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank/ServerBankRepository.java`
- Create: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank/ServerBankRepositoryTest.java`

- [ ] **Step 1: Write the failing repository tests**

Create `ServerBankRepositoryTest.java` with these tests:

```java
package dev.invisiblespiders.havenvault.plugin.persistence.serverbank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerBankRepositoryTest {
    private static final Path MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V5__server_bank_foundation.sql"
    );

    @TempDir
    private Path tempDir;

    @Test
    void balanceDefaultsToZero() throws Exception {
        ServerBankRepository repo = new ServerBankRepository(migratedDataSource("default.db"));

        ServerBankBalanceRecord balance = repo.balance();

        assertThat(balance.balance()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void donationIncreasesBalanceAndRecordsTransaction() throws Exception {
        ServerBankRepository repo = new ServerBankRepository(migratedDataSource("donation.db"));
        UUID playerId = UUID.fromString("00000000-0000-0000-0000-000000000101");

        ServerBankBalanceRecord balance = repo.recordDonation(
            playerId,
            "SpiderFriend",
            new BigDecimal("125.50"),
            "serverbank-command"
        );

        assertThat(balance.balance()).isEqualByComparingTo(new BigDecimal("125.50"));
        List<ServerBankTransactionRecord> transactions = repo.recentTransactions(10);
        assertThat(transactions).hasSize(1);
        assertThat(transactions.getFirst().type()).isEqualTo(ServerBankTransactionType.PLAYER_DONATION);
        assertThat(transactions.getFirst().playerId()).contains(playerId);
        assertThat(transactions.getFirst().playerName()).contains("SpiderFriend");
        assertThat(transactions.getFirst().amount()).isEqualByComparingTo(new BigDecimal("125.50"));
        assertThat(transactions.getFirst().balanceAfter()).isEqualByComparingTo(new BigDecimal("125.50"));
        assertThat(transactions.getFirst().reason()).contains("serverbank-command");
    }

    @Test
    void adminAddAndRemoveAdjustBalanceAndRecordTransactions() throws Exception {
        ServerBankRepository repo = new ServerBankRepository(migratedDataSource("admin.db"));

        repo.recordAdminAdjustment(
            new BigDecimal("500.00"),
            "Console",
            "seed balance"
        );
        ServerBankBalanceRecord balance = repo.recordAdminAdjustment(
            new BigDecimal("-125.00"),
            "Console",
            "event correction"
        );

        assertThat(balance.balance()).isEqualByComparingTo(new BigDecimal("375.00"));
        assertThat(repo.recentTransactions(10))
            .extracting(ServerBankTransactionRecord::type)
            .containsExactly(
                ServerBankTransactionType.ADMIN_ADJUSTMENT,
                ServerBankTransactionType.ADMIN_ADJUSTMENT
            );
    }

    @Test
    void removeCannotMakeBalanceNegative() throws Exception {
        ServerBankRepository repo = new ServerBankRepository(migratedDataSource("negative.db"));

        assertThatThrownBy(() -> repo.recordAdminAdjustment(
            new BigDecimal("-1.00"),
            "Console",
            "bad correction"
        )).isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("Insufficient server-bank balance");
    }

    @Test
    void recentTransactionsHonorsLimitAndNewestFirst() throws Exception {
        ServerBankRepository repo = new ServerBankRepository(migratedDataSource("recent.db"));

        repo.recordAdminAdjustment(new BigDecimal("1.00"), "Console", "one");
        repo.recordAdminAdjustment(new BigDecimal("2.00"), "Console", "two");
        repo.recordAdminAdjustment(new BigDecimal("3.00"), "Console", "three");

        List<ServerBankTransactionRecord> transactions = repo.recentTransactions(2);

        assertThat(transactions).hasSize(2);
        assertThat(transactions.get(0).reason()).contains("three");
        assertThat(transactions.get(1).reason()).contains("two");
    }

    private DataSource migratedDataSource(String fileName) throws Exception {
        DataSource ds = new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve(fileName));
        try (Connection c = ds.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate(Files.readString(MIGRATION));
        }
        return ds;
    }
}
```

- [ ] **Step 2: Run the repository test to verify it fails**

Run:

```powershell
.\gradlew.bat :havenvault-plugin:test --tests "*ServerBankRepositoryTest"
```

Expected: compilation fails because the server-bank repository classes and migration do not exist.

- [ ] **Step 3: Add the V5 migration**

Create `V5__server_bank_foundation.sql`:

```sql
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
```

Append this line to `migrations.index`:

```text
V5__server_bank_foundation.sql
```

- [ ] **Step 4: Add records and enum**

Create `ServerBankTransactionType.java`:

```java
package dev.invisiblespiders.havenvault.plugin.persistence.serverbank;

public enum ServerBankTransactionType {
    PLAYER_DONATION,
    ADMIN_ADJUSTMENT,
    EVENT_COST,
    REROLL_COST,
    REFUND
}
```

Create `ServerBankBalanceRecord.java`:

```java
package dev.invisiblespiders.havenvault.plugin.persistence.serverbank;

import java.math.BigDecimal;
import java.time.Instant;

public record ServerBankBalanceRecord(
    BigDecimal balance,
    Instant updatedAt
) {}
```

Create `ServerBankTransactionRecord.java`:

```java
package dev.invisiblespiders.havenvault.plugin.persistence.serverbank;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public record ServerBankTransactionRecord(
    long id,
    ServerBankTransactionType type,
    BigDecimal amount,
    BigDecimal balanceAfter,
    Optional<UUID> playerId,
    Optional<String> playerName,
    Optional<String> actorName,
    Optional<String> reason,
    Instant createdAt
) {}
```

- [ ] **Step 5: Add repository implementation**

Create `ServerBankRepository.java`:

```java
package dev.invisiblespiders.havenvault.plugin.persistence.serverbank;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;

public final class ServerBankRepository {
    private static final int LEDGER_ID = 1;

    private static final String ENSURE_LEDGER_SQL = """
        INSERT INTO havenvault_server_bank_ledger (ledger_id, balance)
        SELECT 1, 0.00
        WHERE NOT EXISTS (
            SELECT 1 FROM havenvault_server_bank_ledger WHERE ledger_id = 1
        )
        """;

    private static final String FIND_BALANCE_SQL = """
        SELECT balance, updated_at
        FROM havenvault_server_bank_ledger
        WHERE ledger_id = ?
        """;

    private static final String UPDATE_BALANCE_SQL = """
        UPDATE havenvault_server_bank_ledger
        SET balance = ?,
            updated_at = CURRENT_TIMESTAMP
        WHERE ledger_id = ?
        """;

    private static final String INSERT_TRANSACTION_SQL = """
        INSERT INTO havenvault_server_bank_transactions
            (type, amount, balance_after, player_id, player_name, actor_name, reason)
        VALUES (?, ?, ?, ?, ?, ?, ?)
        """;

    private static final String RECENT_TRANSACTIONS_SQL = """
        SELECT id, type, amount, balance_after, player_id, player_name, actor_name, reason, created_at
        FROM havenvault_server_bank_transactions
        ORDER BY id DESC
        LIMIT ?
        """;

    private final DataSource dataSource;

    public ServerBankRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    public ServerBankBalanceRecord balance() throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            ensureLedger(conn);
            return findBalance(conn);
        }
    }

    public ServerBankBalanceRecord recordDonation(
        UUID playerId,
        String playerName,
        BigDecimal amount,
        String reason
    ) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(playerName, "playerName");
        return applyTransaction(
            ServerBankTransactionType.PLAYER_DONATION,
            amount,
            Optional.of(playerId),
            Optional.of(playerName),
            Optional.empty(),
            Optional.ofNullable(reason)
        );
    }

    public ServerBankBalanceRecord recordAdminAdjustment(
        BigDecimal amount,
        String actorName,
        String reason
    ) throws SQLException {
        Objects.requireNonNull(actorName, "actorName");
        Objects.requireNonNull(reason, "reason");
        return applyTransaction(
            ServerBankTransactionType.ADMIN_ADJUSTMENT,
            amount,
            Optional.empty(),
            Optional.empty(),
            Optional.of(actorName),
            Optional.of(reason)
        );
    }

    public List<ServerBankTransactionRecord> recentTransactions(int limit) throws SQLException {
        if (limit <= 0) {
            return List.of();
        }
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(RECENT_TRANSACTIONS_SQL)) {
            ps.setInt(1, limit);
            List<ServerBankTransactionRecord> rows = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(mapTransaction(rs));
                }
            }
            return List.copyOf(rows);
        }
    }

    private ServerBankBalanceRecord applyTransaction(
        ServerBankTransactionType type,
        BigDecimal amount,
        Optional<UUID> playerId,
        Optional<String> playerName,
        Optional<String> actorName,
        Optional<String> reason
    ) throws SQLException {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(amount, "amount");
        if (amount.compareTo(BigDecimal.ZERO) == 0) {
            throw new IllegalArgumentException("amount must not be zero");
        }
        ServerBankBalanceRecord[] result = {null};
        inTransaction(conn -> {
            ensureLedger(conn);
            ServerBankBalanceRecord current = findBalance(conn);
            BigDecimal next = current.balance().add(amount);
            if (next.compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalStateException("Insufficient server-bank balance.");
            }
            updateBalance(conn, next);
            insertTransaction(conn, type, amount, next, playerId, playerName, actorName, reason);
            result[0] = findBalance(conn);
        });
        return result[0];
    }

    private void ensureLedger(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(ENSURE_LEDGER_SQL)) {
            ps.executeUpdate();
        }
    }

    private ServerBankBalanceRecord findBalance(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(FIND_BALANCE_SQL)) {
            ps.setInt(1, LEDGER_ID);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("Server-bank ledger row missing.");
                }
                Timestamp updatedAt = rs.getTimestamp("updated_at");
                return new ServerBankBalanceRecord(
                    rs.getBigDecimal("balance"),
                    updatedAt.toInstant()
                );
            }
        }
    }

    private void updateBalance(Connection conn, BigDecimal balance) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(UPDATE_BALANCE_SQL)) {
            ps.setBigDecimal(1, balance);
            ps.setInt(2, LEDGER_ID);
            ps.executeUpdate();
        }
    }

    private void insertTransaction(
        Connection conn,
        ServerBankTransactionType type,
        BigDecimal amount,
        BigDecimal balanceAfter,
        Optional<UUID> playerId,
        Optional<String> playerName,
        Optional<String> actorName,
        Optional<String> reason
    ) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(INSERT_TRANSACTION_SQL)) {
            ps.setString(1, type.name());
            ps.setBigDecimal(2, amount);
            ps.setBigDecimal(3, balanceAfter);
            ps.setString(4, playerId.map(UUID::toString).orElse(null));
            ps.setString(5, playerName.orElse(null));
            ps.setString(6, actorName.orElse(null));
            ps.setString(7, reason.orElse(null));
            ps.executeUpdate();
        }
    }

    private static ServerBankTransactionRecord mapTransaction(ResultSet rs) throws SQLException {
        String playerId = rs.getString("player_id");
        Timestamp createdAt = rs.getTimestamp("created_at");
        return new ServerBankTransactionRecord(
            rs.getLong("id"),
            ServerBankTransactionType.valueOf(rs.getString("type")),
            rs.getBigDecimal("amount"),
            rs.getBigDecimal("balance_after"),
            Optional.ofNullable(playerId).map(UUID::fromString),
            Optional.ofNullable(rs.getString("player_name")),
            Optional.ofNullable(rs.getString("actor_name")),
            Optional.ofNullable(rs.getString("reason")),
            createdAt.toInstant()
        );
    }

    private void inTransaction(TransactionWork work) throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            boolean original = conn.getAutoCommit();
            try {
                conn.setAutoCommit(false);
                work.execute(conn);
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                try { conn.rollback(); } catch (SQLException rollback) { e.addSuppressed(rollback); }
                throw e;
            } finally {
                conn.setAutoCommit(original);
            }
        }
    }

    @FunctionalInterface
    private interface TransactionWork {
        void execute(Connection connection) throws SQLException;
    }
}
```

- [ ] **Step 6: Run the repository test to verify it passes**

Run:

```powershell
.\gradlew.bat :havenvault-plugin:test --tests "*ServerBankRepositoryTest"
```

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 7: Commit repository work**

Run:

```powershell
git add havenvault-plugin/src/main/resources/db/havenvault/V5__server_bank_foundation.sql havenvault-plugin/src/main/resources/db/havenvault/migrations.index havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank/ServerBankRepositoryTest.java
git commit -m "Add server bank ledger persistence"
```

---

### Task 2: Add Server-Bank Service With Economy Donation Flow

**Files:**

- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/ServerBankService.java`
- Create: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/ServerBankServiceTest.java`

- [ ] **Step 1: Write the failing service tests**

Create `ServerBankServiceTest.java`:

```java
package dev.invisiblespiders.havenvault.plugin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerBankServiceTest {
    private static final UUID PLAYER_ID =
        UUID.fromString("00000000-0000-0000-0000-000000000202");
    private static final Path MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V5__server_bank_foundation.sql"
    );

    @TempDir
    private Path tempDir;

    private ServerBankRepository repository;
    private HavenEconomyService economy;
    private ServerBankService service;

    @BeforeEach
    void setUp() throws Exception {
        DataSource dataSource = new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve("server-bank.db"));
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate(Files.readString(MIGRATION));
        }
        repository = new ServerBankRepository(dataSource);
        economy = mock(HavenEconomyService.class);
        when(economy.isMoneyAvailable()).thenReturn(true);
        service = new ServerBankService(repository, economy);
    }

    @Test
    void donateWithdrawsWalletAndIncreasesServerBank() throws Exception {
        when(economy.has(PLAYER_ID, 25.00)).thenReturn(true);
        when(economy.withdraw(PLAYER_ID, 25.00)).thenReturn(true);

        VaultResult<ServerBankBalanceRecord> result = service.donate(
            PLAYER_ID,
            "SpiderFriend",
            new BigDecimal("25.00")
        );

        assertThat(result.succeeded()).isTrue();
        assertThat(result.value()).isPresent();
        assertThat(result.value().orElseThrow().balance()).isEqualByComparingTo(new BigDecimal("25.00"));
        verify(economy).isMoneyAvailable();
        verify(economy).has(PLAYER_ID, 25.00);
        verify(economy).withdraw(PLAYER_ID, 25.00);
    }

    @Test
    void donateRejectsInsufficientWalletBalance() {
        when(economy.has(PLAYER_ID, 25.00)).thenReturn(false);

        VaultResult<ServerBankBalanceRecord> result = service.donate(
            PLAYER_ID,
            "SpiderFriend",
            new BigDecimal("25.00")
        );

        assertThat(result.succeeded()).isFalse();
        assertThat(result.failure()).contains(VaultFailure.INSUFFICIENT_FUNDS);
        verify(economy).isMoneyAvailable();
        verify(economy).has(PLAYER_ID, 25.00);
        verifyNoMoreInteractions(economy);
    }

    @Test
    void donateCompensatesWalletWhenRepositoryFailsAfterWithdrawal() throws Exception {
        ServerBankService failing = new ServerBankService(
            new ServerBankRepository(new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve("missing-schema.db"))),
            economy
        );
        when(economy.has(PLAYER_ID, 25.00)).thenReturn(true);
        when(economy.withdraw(PLAYER_ID, 25.00)).thenReturn(true);

        VaultResult<ServerBankBalanceRecord> result = failing.donate(
            PLAYER_ID,
            "SpiderFriend",
            new BigDecimal("25.00")
        );

        assertThat(result.succeeded()).isFalse();
        verify(economy).isMoneyAvailable();
        verify(economy).has(PLAYER_ID, 25.00);
        verify(economy).withdraw(PLAYER_ID, 25.00);
        verify(economy).deposit(PLAYER_ID, 25.00);
    }

    @Test
    void adminAdjustmentCanAddAndRemoveFunds() {
        service.adjust(new BigDecimal("100.00"), "Console", "seed");

        VaultResult<ServerBankBalanceRecord> result =
            service.adjust(new BigDecimal("-40.00"), "Console", "correction");

        assertThat(result.succeeded()).isTrue();
        assertThat(result.value()).isPresent();
        assertThat(result.value().orElseThrow().balance()).isEqualByComparingTo(new BigDecimal("60.00"));
    }

    @Test
    void adminAdjustmentRejectsNegativeResult() {
        VaultResult<ServerBankBalanceRecord> result =
            service.adjust(new BigDecimal("-1.00"), "Console", "too much");

        assertThat(result.succeeded()).isFalse();
        assertThat(result.message()).contains("Insufficient server-bank balance");
    }
}
```

- [ ] **Step 2: Run the service test to verify it fails**

Run:

```powershell
.\gradlew.bat :havenvault-plugin:test --tests "*ServerBankServiceTest"
```

Expected: compilation fails because `ServerBankService` does not exist.

- [ ] **Step 3: Implement `ServerBankService`**

Create `ServerBankService.java`:

```java
package dev.invisiblespiders.havenvault.plugin.service;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionRecord;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class ServerBankService {
    private static final String ECONOMY_UNAVAILABLE = "Economy is not available.";

    private final ServerBankRepository repository;
    private final HavenEconomyService economy;

    public ServerBankService(ServerBankRepository repository, HavenEconomyService economy) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.economy = economy;
    }

    public VaultResult<ServerBankBalanceRecord> balance() {
        try {
            return VaultResult.success(repository.balance());
        } catch (SQLException | RuntimeException e) {
            return failure(e);
        }
    }

    public VaultResult<ServerBankBalanceRecord> donate(UUID playerId, String playerName, BigDecimal amount) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(playerName, "playerName");
        Objects.requireNonNull(amount, "amount");
        if (economy == null || !economy.isMoneyAvailable()) {
            return VaultResult.failure(VaultFailure.ECONOMY_UNAVAILABLE, ECONOMY_UNAVAILABLE);
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Amount must be positive.");
        }

        double walletAmount = amount.setScale(2, RoundingMode.HALF_UP).doubleValue();
        if (!economy.has(playerId, walletAmount)) {
            return VaultResult.failure(VaultFailure.INSUFFICIENT_FUNDS, "Insufficient wallet balance.");
        }
        if (!economy.withdraw(playerId, walletAmount)) {
            return VaultResult.failure(VaultFailure.INSUFFICIENT_FUNDS, "Insufficient wallet balance.");
        }

        try {
            return VaultResult.success(repository.recordDonation(
                playerId,
                playerName,
                amount,
                "serverbank-command"
            ));
        } catch (SQLException | RuntimeException e) {
            economy.deposit(playerId, walletAmount);
            return failure(e);
        }
    }

    public VaultResult<ServerBankBalanceRecord> adjust(
        BigDecimal amount,
        String actorName,
        String reason
    ) {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(actorName, "actorName");
        Objects.requireNonNull(reason, "reason");
        if (amount.compareTo(BigDecimal.ZERO) == 0) {
            return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Amount must not be zero.");
        }
        try {
            return VaultResult.success(repository.recordAdminAdjustment(amount, actorName, reason));
        } catch (SQLException | RuntimeException e) {
            return failure(e);
        }
    }

    public List<ServerBankTransactionRecord> recentTransactions(int limit) {
        try {
            return repository.recentTransactions(limit);
        } catch (SQLException | RuntimeException e) {
            return List.of();
        }
    }

    private static <T> VaultResult<T> failure(Exception e) {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, e.getMessage());
    }
}
```

- [ ] **Step 4: Run service tests**

Run:

```powershell
.\gradlew.bat :havenvault-plugin:test --tests "*ServerBankServiceTest"
```

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 5: Commit service work**

Run:

```powershell
git add havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/ServerBankService.java havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/ServerBankServiceTest.java
git commit -m "Add server bank service"
```

---

### Task 3: Add Player Command, Admin Commands, And Configurable Messages

**Files:**

- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/command/ServerBankCommand.java`
- Create: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/command/ServerBankCommandTest.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/command/VaultCommand.java`
- Modify: `havenvault-plugin/src/main/resources/messages.yml`
- Modify: `havenvault-plugin/src/main/resources/config.yml`
- Modify: `havenvault-plugin/src/main/resources/plugin.yml`

- [ ] **Step 1: Write command helper tests**

Create `ServerBankCommandTest.java`:

```java
package dev.invisiblespiders.havenvault.plugin.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ServerBankCommandTest {
    @Test
    void parseAmountAcceptsPositiveDecimals() {
        Optional<BigDecimal> amount = ServerBankCommand.parsePositiveAmount("12.34");

        assertThat(amount).contains(new BigDecimal("12.34"));
    }

    @Test
    void parseAmountRejectsZeroNegativeAndInvalidText() {
        assertThat(ServerBankCommand.parsePositiveAmount("0")).isEmpty();
        assertThat(ServerBankCommand.parsePositiveAmount("-1")).isEmpty();
        assertThat(ServerBankCommand.parsePositiveAmount("nope")).isEmpty();
    }

    @Test
    void joinReasonPreservesWordsAfterStartIndex() {
        String reason = ServerBankCommand.joinReason(
            new String[] {"admin", "serverbank", "add", "100", "opening", "funds"},
            4
        );

        assertThat(reason).isEqualTo("opening funds");
    }
}
```

- [ ] **Step 2: Run command helper tests to verify they fail**

Run:

```powershell
.\gradlew.bat :havenvault-plugin:test --tests "*ServerBankCommandTest"
```

Expected: compilation fails because `ServerBankCommand` does not exist.

- [ ] **Step 3: Add player command implementation**

Create `ServerBankCommand.java`:

```java
package dev.invisiblespiders.havenvault.plugin.command;

import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
import dev.invisiblespiders.havenvault.plugin.service.ServerBankService;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class ServerBankCommand implements CommandExecutor, TabCompleter {
    private final ServerBankService serverBankService;
    private final Messages messages;

    public ServerBankCommand(ServerBankService serverBankService, Messages messages) {
        this.serverBankService = Objects.requireNonNull(serverBankService, "serverBankService");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("balance")) {
            handleBalance(sender);
            return true;
        }
        if (args[0].equalsIgnoreCase("deposit")) {
            handleDeposit(sender, args);
            return true;
        }
        messages.send(sender, "server-bank.usage", "&cUsage: /serverbank [balance|deposit] [amount]");
        return true;
    }

    private void handleBalance(CommandSender sender) {
        VaultResult<ServerBankBalanceRecord> result = serverBankService.balance();
        if (result.succeeded()) {
            result.value().ifPresent(balance -> messages.send(
                sender,
                "server-bank.balance",
                "&6Server bank: &f{balance}",
                Map.of("balance", balance.balance().toPlainString())
            ));
        } else {
            messages.send(sender, "server-bank.failed", "&cServer bank failed: {reason}",
                Map.of("reason", result.message()));
        }
    }

    private void handleDeposit(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player.players-only", "&cThis command can only be used by players.");
            return;
        }
        if (args.length < 2) {
            messages.send(player, "server-bank.deposit-usage", "&cUsage: /serverbank deposit <amount>");
            return;
        }
        Optional<BigDecimal> amount = parsePositiveAmount(args[1]);
        if (amount.isEmpty()) {
            messages.send(player, "server-bank.invalid-amount", "&cInvalid server-bank amount: {amount}",
                Map.of("amount", args[1]));
            return;
        }
        VaultResult<ServerBankBalanceRecord> result = serverBankService.donate(
            player.getUniqueId(),
            player.getName(),
            amount.get()
        );
        if (result.succeeded()) {
            result.value().ifPresent(balance -> messages.send(
                player,
                "server-bank.deposit-success",
                "&aDonated &f{amount}&a to the server bank. Balance: &f{balance}",
                Map.of(
                    "amount", amount.get().toPlainString(),
                    "balance", balance.balance().toPlainString()
                )
            ));
        } else if (result.failure().filter(f -> f == VaultFailure.INSUFFICIENT_FUNDS).isPresent()) {
            messages.send(player, "server-bank.insufficient-wallet", "&cInsufficient wallet balance.");
        } else {
            messages.send(player, "server-bank.deposit-failed", "&cServer-bank deposit failed: {reason}",
                Map.of("reason", result.message()));
        }
    }

    static Optional<BigDecimal> parsePositiveAmount(String raw) {
        try {
            BigDecimal amount = new BigDecimal(raw);
            return amount.compareTo(BigDecimal.ZERO) > 0 ? Optional.of(amount) : Optional.empty();
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    static String joinReason(String[] args, int startIndex) {
        if (args.length <= startIndex) {
            return "";
        }
        return String.join(" ", Arrays.copyOfRange(args, startIndex, args.length));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            return List.of("balance", "deposit").stream()
                .filter(option -> option.startsWith(args[0].toLowerCase()))
                .toList();
        }
        return List.of();
    }
}
```

- [ ] **Step 4: Add configurable defaults**

Add this to `config.yml`:

```yaml
server-bank:
  enabled: true
```

Add this to `messages.yml`:

```yaml
server-bank:
  usage: "&cUsage: /serverbank [balance|deposit] [amount]"
  balance: "&6Server bank: &f{balance}"
  failed: "&cServer bank failed: {reason}"
  deposit-usage: "&cUsage: /serverbank deposit <amount>"
  invalid-amount: "&cInvalid server-bank amount: {amount}"
  deposit-success: "&aDonated &f{amount}&a to the server bank. Balance: &f{balance}"
  deposit-failed: "&cServer-bank deposit failed: {reason}"
  insufficient-wallet: "&cInsufficient wallet balance."

admin:
  server-bank:
    no-permission: "You do not have permission to administer the server bank."
    usage: "Usage: /vault admin serverbank <balance|add|remove> ..."
    balance: "Server bank balance: {balance}"
    add-usage: "Usage: /vault admin serverbank add <amount> <reason>"
    remove-usage: "Usage: /vault admin serverbank remove <amount> <reason>"
    adjusted: "Server bank adjusted by {amount}. Balance: {balance}"
```

Add this command and permission block to `plugin.yml`:

```yaml
commands:
  serverbank:
    description: View or donate to the HavenVault server bank.
    usage: /serverbank [balance|deposit] [amount]
    aliases: [sbank]
    permission: havenvault.serverbank
permissions:
  havenvault.serverbank:
    description: Allows server bank access.
    default: true
  havenvault.admin.serverbank:
    description: Allows server bank administration.
    default: op
```

Merge these into the existing `commands:` and `permissions:` sections instead of creating duplicate top-level YAML keys.

- [ ] **Step 5: Add admin command handling to `VaultCommand`**

Modify constructor fields to include:

```java
private final ServerBankService serverBankService;
```

Add a constructor parameter after `HavenVaultBankService bankService`:

```java
ServerBankService serverBankService,
```

Assign it:

```java
this.serverBankService = serverBankService;
```

Add import:

```java
import dev.invisiblespiders.havenvault.plugin.service.ServerBankService;
```

Add `serverbank` to admin dispatch:

```java
case "serverbank" -> handleAdminServerBank(sender, args);
```

Add `serverbank` to the admin usage fallback text:

```text
Usage: /hvault admin <storage|bank|serverbank|armory|backup> ...
```

Add this method:

```java
private void handleAdminServerBank(CommandSender sender, String[] args) {
    if (!sender.hasPermission("havenvault.admin.serverbank")) {
        messages.send(sender, "admin.server-bank.no-permission",
            "You do not have permission to administer the server bank.");
        return;
    }
    if (args.length < 3) {
        messages.send(sender, "admin.server-bank.usage",
            "Usage: /vault admin serverbank <balance|add|remove> ...");
        return;
    }
    switch (args[2].toLowerCase()) {
        case "balance" -> {
            VaultResult<ServerBankBalanceRecord> result = serverBankService.balance();
            if (result.succeeded()) {
                result.value().ifPresent(balance -> messages.send(sender,
                    "admin.server-bank.balance",
                    "Server bank balance: {balance}",
                    Map.of("balance", balance.balance().toPlainString())));
            } else {
                sendFailed(sender, result);
            }
        }
        case "add" -> handleAdminServerBankAdjust(sender, args, true);
        case "remove" -> handleAdminServerBankAdjust(sender, args, false);
        default -> messages.send(sender, "admin.server-bank.usage",
            "Usage: /vault admin serverbank <balance|add|remove> ...");
    }
}

private void handleAdminServerBankAdjust(CommandSender sender, String[] args, boolean add) {
    if (args.length < 5) {
        messages.send(sender,
            add ? "admin.server-bank.add-usage" : "admin.server-bank.remove-usage",
            add
                ? "Usage: /vault admin serverbank add <amount> <reason>"
                : "Usage: /vault admin serverbank remove <amount> <reason>");
        return;
    }
    BigDecimal amount;
    try {
        amount = new BigDecimal(args[3]);
    } catch (NumberFormatException e) {
        messages.send(sender, "admin.amount-valid-number", "Amount must be a valid number.");
        return;
    }
    if (amount.compareTo(BigDecimal.ZERO) <= 0) {
        messages.send(sender, "admin.amount-greater-than-zero", "Amount must be greater than 0.");
        return;
    }
    String reason = ServerBankCommand.joinReason(args, 4);
    BigDecimal signed = add ? amount : amount.negate();
    VaultResult<ServerBankBalanceRecord> result =
        serverBankService.adjust(signed, sender.getName(), reason);
    if (result.succeeded()) {
        result.value().ifPresent(balance -> messages.send(sender,
            "admin.server-bank.adjusted",
            "Server bank adjusted by {amount}. Balance: {balance}",
            Map.of(
                "amount", signed.toPlainString(),
                "balance", balance.balance().toPlainString()
            )));
    } else {
        sendFailed(sender, result);
    }
}
```

Add imports:

```java
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
```

Update tab completion:

```java
if (args.length == 2) return filterPrefix(List.of("storage", "bank", "serverbank", "armory", "backup"), args[1]);
```

Add switch case:

```java
case "serverbank" -> completeServerBank(sender, args);
```

Add method:

```java
private List<String> completeServerBank(CommandSender sender, String[] args) {
    if (!sender.hasPermission("havenvault.admin.serverbank")) return List.of();
    if (args.length == 3) return filterPrefix(List.of("balance", "add", "remove"), args[2]);
    return List.of();
}
```

- [ ] **Step 6: Run command tests**

Run:

```powershell
.\gradlew.bat :havenvault-plugin:test --tests "*ServerBankCommandTest"
```

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 7: Commit command/resources work**

Run:

```powershell
git add havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/command/ServerBankCommand.java havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/command/VaultCommand.java havenvault-plugin/src/main/resources/messages.yml havenvault-plugin/src/main/resources/config.yml havenvault-plugin/src/main/resources/plugin.yml havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/command/ServerBankCommandTest.java
git commit -m "Add server bank commands"
```

---

### Task 4: Add Backup Export

**Files:**

- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/backup/ServerBankBackupSystem.java`
- Create: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/backup/ServerBankBackupSystemTest.java`

- [ ] **Step 1: Write failing backup test**

Create `ServerBankBackupSystemTest.java`:

```java
package dev.invisiblespiders.havenvault.plugin.backup;

import static org.assertj.core.api.Assertions.assertThat;

import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerBankBackupSystemTest {
    private static final Path MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V5__server_bank_foundation.sql"
    );

    @TempDir
    private Path tempDir;

    @Test
    void exportWritesBalanceAndTransactions() throws Exception {
        DataSource dataSource = new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve("server-bank.db"));
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate(Files.readString(MIGRATION));
        }
        ServerBankRepository repository = new ServerBankRepository(dataSource);
        repository.recordDonation(
            UUID.fromString("00000000-0000-0000-0000-000000000303"),
            "SpiderFriend",
            new BigDecimal("45.00"),
            "test"
        );
        Path output = tempDir.resolve("server-bank.json.gz");

        new ServerBankBackupSystem(repository).export(output);

        String json;
        try (GZIPInputStream gzip = new GZIPInputStream(Files.newInputStream(output));
             InputStreamReader reader = new InputStreamReader(gzip, StandardCharsets.UTF_8)) {
            StringBuilder builder = new StringBuilder();
            char[] buffer = new char[1024];
            int read;
            while ((read = reader.read(buffer)) != -1) {
                builder.append(buffer, 0, read);
            }
            json = builder.toString();
        }
        assertThat(json).contains("\"balance\":\"45.00\"");
        assertThat(json).contains("\"type\":\"PLAYER_DONATION\"");
        assertThat(json).contains("\"playerName\":\"SpiderFriend\"");
    }
}
```

- [ ] **Step 2: Run the backup test to verify it fails**

Run:

```powershell
.\gradlew.bat :havenvault-plugin:test --tests "*ServerBankBackupSystemTest"
```

Expected: compilation fails because `ServerBankBackupSystem` does not exist.

- [ ] **Step 3: Implement backup system**

Create `ServerBankBackupSystem.java`:

```java
package dev.invisiblespiders.havenvault.plugin.backup;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionRecord;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.zip.GZIPOutputStream;

public final class ServerBankBackupSystem implements BackupSystem {
    private static final Gson GSON = new GsonBuilder().create();

    private final ServerBankRepository repository;

    public ServerBankBackupSystem(ServerBankRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    @Override
    public String systemName() {
        return "server-bank";
    }

    @Override
    public void export(Path outputFile) throws IOException {
        ServerBankBalanceRecord balance;
        List<ServerBankTransactionRecord> transactions;
        try {
            balance = repository.balance();
            transactions = repository.recentTransactions(500);
        } catch (SQLException e) {
            throw new IOException("Failed to read server bank for backup: " + e.getMessage(), e);
        }

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("balance", balance.balance().toPlainString());
        root.put("updatedAt", balance.updatedAt().toString());
        root.put("transactions", toTransactionRows(transactions));

        try (GZIPOutputStream gzip = new GZIPOutputStream(Files.newOutputStream(outputFile));
             Writer writer = new OutputStreamWriter(gzip, StandardCharsets.UTF_8)) {
            GSON.toJson(root, writer);
        }
    }

    private static List<Map<String, Object>> toTransactionRows(List<ServerBankTransactionRecord> records) {
        List<Map<String, Object>> rows = new ArrayList<>(records.size());
        for (ServerBankTransactionRecord record : records) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", record.id());
            row.put("type", record.type().name());
            row.put("amount", record.amount().toPlainString());
            row.put("balanceAfter", record.balanceAfter().toPlainString());
            row.put("playerId", record.playerId().map(Object::toString).orElse(null));
            row.put("playerName", record.playerName().orElse(null));
            row.put("actorName", record.actorName().orElse(null));
            row.put("reason", record.reason().orElse(null));
            row.put("createdAt", record.createdAt().toString());
            rows.add(row);
        }
        return rows;
    }
}
```

- [ ] **Step 4: Run backup test**

Run:

```powershell
.\gradlew.bat :havenvault-plugin:test --tests "*ServerBankBackupSystemTest"
```

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 5: Commit backup system**

Run:

```powershell
git add havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/backup/ServerBankBackupSystem.java havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/backup/ServerBankBackupSystemTest.java
git commit -m "Add server bank backups"
```

---

### Task 5: Wire Plugin Bootstrap

**Files:**

- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/HavenVaultPlugin.java`
- Modify: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/PluginDescriptorTest.java`
- Modify: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/ConfigMergeTest.java`
- Modify: `README.md`

- [ ] **Step 1: Add descriptor and README assertions**

Modify `PluginDescriptorTest#pluginDescriptorDeclaresCommandsDependenciesAndPermissions` by adding these assertions after the existing `deposit` command assertions:

```java
assertCommand(plugin, "serverbank", "sbank");
assertCommandPermission(plugin, "serverbank", "havenvault.serverbank");
```

Add these permission assertions after the existing `havenvault.admin.backup` assertion:

```java
assertPermission(pluginDescriptor, "havenvault.serverbank");
assertPermission(pluginDescriptor, "havenvault.admin.serverbank");
```

Modify `PluginDescriptorTest#readmeDocumentsCommandPermissionsAndAdminNodes` by adding these strings to the existing `contains` assertion:

```java
"`/serverbank`",
"`havenvault.serverbank`",
"`havenvault.admin.serverbank`"
```

Modify `PluginDescriptorTest#configDefinesSafeBaselineStorageBankArmoryBackupAndDateBehavior` by adding:

```java
assertThat(config.getBoolean("server-bank.enabled")).isTrue();
```

Modify `PluginDescriptorTest#messagesCoverPlayerAndAdminResourceOutcomes` by adding:

```java
assertMessage(messages, "server-bank.deposit-success");
assertMessage(messages, "admin.server-bank.adjusted");
```

- [ ] **Step 2: Update README command documentation**

Add this bullet near the existing command list:

```markdown
- `/serverbank` - View the community server-bank balance or donate with `/serverbank deposit <amount>`.
```

Add these bullets near the existing permission list:

```markdown
- `havenvault.serverbank` - Allows player access to `/serverbank`.
- `havenvault.admin.serverbank` - Allows server-bank ledger administration.
```

- [ ] **Step 3: Run descriptor/config tests to verify failures**

Run:

```powershell
.\gradlew.bat :havenvault-plugin:test --tests "*PluginDescriptorTest" --tests "*ConfigMergeTest"
```

Expected: tests fail until bootstrap/resources are fully wired.

- [ ] **Step 4: Wire repository, service, command, and backup**

Modify imports in `HavenVaultPlugin.java`:

```java
import dev.invisiblespiders.havenvault.plugin.backup.ServerBankBackupSystem;
import dev.invisiblespiders.havenvault.plugin.command.ServerBankCommand;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRepository;
import dev.invisiblespiders.havenvault.plugin.service.ServerBankService;
```

Add repository local variable:

```java
ServerBankRepository serverBankRepository;
```

Construct it after `bankRepository`:

```java
serverBankRepository = new ServerBankRepository(havenDataSource.getDataSource());
```

Construct service after `BankServiceImpl bankService`:

```java
ServerBankService serverBankService =
    new ServerBankService(serverBankRepository, economyService);
```

Pass it to `createBackupManager` by changing the method call:

```java
BackupManager backupManager = createBackupManager(
    storageRepository,
    bankRepository,
    armoryRepository,
    serverBankRepository
);
```

Pass it to `VaultCommand` by adding the argument after `bankService`:

```java
VaultCommand vaultCommand = new VaultCommand(
    this, backupManager, storageService, bankService, serverBankService, armoryService, upgradeRegistryRef::get,
    () -> guiRef.get().vaultDialog, this::resolvePlayer, messagesService);
```

Register `/serverbank` after `/bank`:

```java
ServerBankCommand serverBankCommand = new ServerBankCommand(serverBankService, messagesService);
Objects.requireNonNull(getCommand("serverbank"), "serverbank command not in plugin.yml")
    .setExecutor(serverBankCommand);
Objects.requireNonNull(getCommand("serverbank")).setTabCompleter(serverBankCommand);
```

Change `createBackupManager` signature:

```java
private BackupManager createBackupManager(
    StorageSlotRepository storageRepository,
    BankAccountRepository bankRepository,
    ArmorySlotRepository armoryRepository,
    ServerBankRepository serverBankRepository
)
```

Add backup system:

```java
new ServerBankBackupSystem(serverBankRepository)
```

Use this list order:

```java
List<BackupSystem> systems = List.of(
    new StorageBackupSystem(storageRepository),
    new BankBackupSystem(bankRepository),
    new ArmoryBackupSystem(armoryRepository),
    new UpgradesBackupSystem(bankRepository),
    new ServerBankBackupSystem(serverBankRepository)
);
```

- [ ] **Step 5: Run focused bootstrap/resource tests**

Run:

```powershell
.\gradlew.bat :havenvault-plugin:test --tests "*PluginDescriptorTest" --tests "*ConfigMergeTest"
```

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 6: Commit bootstrap wiring**

Run:

```powershell
git add README.md havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/HavenVaultPlugin.java havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/PluginDescriptorTest.java havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/ConfigMergeTest.java
git commit -m "Wire server bank into plugin"
```

---

### Task 6: Full Verification And PR Readiness

**Files:**

- Read: `docs/superpowers/specs/2026-06-12-server-bank-design.md`
- Read: `docs/superpowers/plans/2026-06-12-server-bank-ledger-deposits.md`

- [ ] **Step 1: Run full test suite**

Run:

```powershell
.\gradlew.bat test
```

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 2: Run build**

Run:

```powershell
.\gradlew.bat build
```

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 3: Run whitespace check**

Run:

```powershell
git diff --check
```

Expected: no output.

- [ ] **Step 4: Review changed files**

Run:

```powershell
git status -sb
git diff --stat origin/main...HEAD
```

Expected:

- branch contains only server-bank Phase 1 changes
- no unrelated upgrade-confirm or PlaceholderAPI PR changes are present unless those PRs have already merged into `main`

- [ ] **Step 5: Confirm scope against the spec**

Read `docs/superpowers/specs/2026-06-12-server-bank-design.md` and confirm these Phase 1 requirements are complete:

- internal ledger exists
- player deposits are permanent donations
- admin can modify ledger amount
- transaction records exist for deposits and admin adjustments
- messages are configurable through `messages.yml`
- behavior toggle exists in `config.yml`
- backup includes server-bank balance and transactions

Confirm these items are still deferred to later plans:

- refund dialog
- milestones and interest bonus
- server-bank UI
- voting
- event actions
- queued rewards
- reroll votes

- [ ] **Step 6: Commit any final fixes**

If verification caused necessary edits, inspect the exact changed files:

```powershell
git status --short
```

Stage only files that belong to this server-bank phase. For example, if the final edits touched the bootstrap and README, run:

```powershell
git add README.md havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/HavenVaultPlugin.java
git commit -m "Polish server bank ledger phase"
```
