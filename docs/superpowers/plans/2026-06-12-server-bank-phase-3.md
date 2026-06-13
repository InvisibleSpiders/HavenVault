# Server Bank Phase 3 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add server-bank public contribution history, admin history views, and safe donation refunds.

**Architecture:** Keep `havenvault_server_bank_transactions` as the ledger source of truth. Add query methods for public/admin history and add a dedicated refund table keyed by original transaction ID. Commands and dialogs both call the same `ServerBankService` refund method so double-clicks and repeated commands cannot pay twice.

**Tech Stack:** Java 21, Paper dialog API, Bukkit `YamlConfiguration`, SQLite/JDBC migrations, Gradle/JUnit/AssertJ/Mockito.

---

## File Map

- Modify `havenvault-plugin/src/main/resources/config.yml`: add `server-bank.history.*` limits and `server-bank.refunds.enabled`.
- Modify `havenvault-plugin/src/main/resources/gui.yml`: add player contribution rows and admin history/refund dialog text.
- Modify `havenvault-plugin/src/main/resources/messages.yml`: add history/refund command messages.
- Create `havenvault-plugin/src/main/resources/db/havenvault/V6__server_bank_refunds.sql`: refund metadata table.
- Modify `havenvault-plugin/src/main/resources/db/havenvault/migrations.index`: include V6.
- Modify `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank/ServerBankRepository.java`: add history and refund persistence.
- Create `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank/ServerBankRefundRecord.java`: refund metadata view.
- Create `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankHistorySettings.java`: reads config limits and refund toggle.
- Create `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankRefundResult.java`: service refund result payload.
- Modify `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/ServerBankService.java`: expose history and refund methods.
- Modify `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/dialog/ServerBankDialog.java`: show public contributions without blocking donations if history fails.
- Create `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/dialog/ServerBankHistoryDialog.java`: admin deposits/transactions dialogs and refund confirm dialog.
- Modify `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/command/VaultCommand.java`: add `deposits`, `transactions`, and `refund`.
- Modify `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/HavenVaultPlugin.java`: load settings and pass admin dialog settings.
- Modify existing tests under `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/...`.

---

### Task 1: History Configuration And Repository Queries

**Files:**
- Modify: `havenvault-plugin/src/main/resources/config.yml`
- Modify: `havenvault-plugin/src/main/resources/gui.yml`
- Modify: `havenvault-plugin/src/main/resources/messages.yml`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankHistorySettings.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank/ServerBankRepository.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank/ServerBankRepositoryTest.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankHistorySettingsTest.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/PluginDescriptorTest.java`

- [ ] **Step 1: Write failing repository test for public contributions**

Add a test that records wallet donations, bank-transfer donations, and admin adjustments, then expects `recentPlayerContributions(10)` to return only `PLAYER_DONATION` rows whose `reason` is `donation` or `bank-transfer`, newest first.

- [ ] **Step 2: Run repository test to verify RED**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRepositoryTest
```

Expected: compile failure or test failure because `recentPlayerContributions` does not exist.

- [ ] **Step 3: Implement repository history queries**

Add SQL constants:

```java
private static final String FIND_RECENT_PLAYER_CONTRIBUTIONS_SQL = """
    SELECT id, type, amount, balance_after, player_id, player_name, actor_name, reason, created_at
    FROM havenvault_server_bank_transactions
    WHERE type = ?
      AND reason IN ('donation', 'bank-transfer')
    ORDER BY created_at DESC, id DESC
    LIMIT ?
    """;
```

Add:

```java
public List<ServerBankTransactionRecord> recentPlayerContributions(int limit) throws SQLException {
    if (limit <= 0) {
        throw new IllegalArgumentException("limit must be positive");
    }
    List<ServerBankTransactionRecord> transactions = new ArrayList<>();
    try (Connection conn = dataSource.getConnection();
         PreparedStatement ps = conn.prepareStatement(FIND_RECENT_PLAYER_CONTRIBUTIONS_SQL)) {
        ps.setString(1, ServerBankTransactionType.PLAYER_DONATION.name());
        ps.setInt(2, limit);
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                transactions.add(mapTransaction(rs));
            }
        }
    }
    return List.copyOf(transactions);
}
```

- [ ] **Step 4: Add settings reader and defaults**

Create `ServerBankHistorySettings` with:

```java
public record ServerBankHistorySettings(
    int publicContributionsLimit,
    int adminDepositsLimit,
    int adminTransactionsLimit,
    boolean refundsEnabled
) {
    public static ServerBankHistorySettings from(FileConfiguration config) {
        return new ServerBankHistorySettings(
            Math.max(1, config.getInt("server-bank.history.public-contributions-limit", 10)),
            Math.max(1, config.getInt("server-bank.history.admin-deposits-limit", 10)),
            Math.max(1, config.getInt("server-bank.history.admin-transactions-limit", 10)),
            config.getBoolean("server-bank.refunds.enabled", true)
        );
    }
}
```

- [ ] **Step 5: Verify GREEN**

Run the same focused tests, then commit:

```powershell
git add havenvault-plugin/src/main/resources/config.yml havenvault-plugin/src/main/resources/gui.yml havenvault-plugin/src/main/resources/messages.yml havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankHistorySettings.java havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank/ServerBankRepository.java havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank/ServerBankRepositoryTest.java havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankHistorySettingsTest.java havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/PluginDescriptorTest.java
git commit -m "Add server bank history settings"
```

### Task 2: Player Public Contributions In Server Bank Dialog

**Files:**
- Modify: `GuiSettings.ServerBankDialogSettings`
- Modify: `ServerBankDialog`
- Test: `ServerBankDialogTest`

- [ ] **Step 1: Add failing formatter tests**

Test a helper that turns contribution rows into dialog body lines using placeholders `{transaction_id}`, `{player}`, `{amount}`, `{source}`, and `{created_at}`.

- [ ] **Step 2: Implement display helpers**

Add GUI settings:

```yaml
contributions-heading: "&6Recent Contributions"
contributions-empty: "&7No public contributions yet."
contributions-unavailable: "&cContribution history is unavailable."
contribution-row-format: "&7#{transaction_id} &f{player}&7 donated &f{amount}&7 via &f{source}&7 at &f{created_at}"
```

In `ServerBankDialog.show`, call `serverBankService.recentPlayerContributions(historySettings.publicContributionsLimit())` and append rows after milestone text. If history lookup fails, show `contributions-unavailable` and still render deposit controls.

- [ ] **Step 3: Verify and commit**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.dialog.ServerBankDialogTest
```

Commit:

```powershell
git commit -m "Show server bank public contributions"
```

### Task 3: Refund Persistence

**Files:**
- Create: `V6__server_bank_refunds.sql`
- Modify: `migrations.index`
- Create: `ServerBankRefundRecord`
- Modify: `ServerBankRepository`
- Test: `ServerBankRepositoryTest`

- [ ] **Step 1: Write failing tests**

Cover `findTransaction(id)`, `findRefundByOriginalTransactionId(id)`, and `recordRefund(...)`. Assert duplicate refunds are rejected by a unique key.

- [ ] **Step 2: Add migration**

Create:

```sql
CREATE TABLE IF NOT EXISTS havenvault_server_bank_refunds (
    original_transaction_id INTEGER NOT NULL PRIMARY KEY,
    refund_transaction_id   INTEGER NOT NULL,
    actor_name              VARCHAR(64) NOT NULL,
    reason                  VARCHAR(255) NOT NULL,
    created_at              TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (original_transaction_id) REFERENCES havenvault_server_bank_transactions(id),
    FOREIGN KEY (refund_transaction_id) REFERENCES havenvault_server_bank_transactions(id)
);
```

- [ ] **Step 3: Add atomic refund transaction**

Repository method records a negative `REFUND` transaction and inserts refund metadata in one DB transaction. It must return the new balance and refund row.

- [ ] **Step 4: Verify and commit**

Run repository tests and commit:

```powershell
git commit -m "Add server bank refund persistence"
```

### Task 4: Refund Service

**Files:**
- Create: `ServerBankRefundResult`
- Modify: `ServerBankService`
- Test: `ServerBankServiceTest`

- [ ] **Step 1: Write failing service tests**

Cover unknown transaction, non-donation transaction, already refunded, missing reason, insufficient server-bank funds, payout failure, successful refund, ledger failure after payout compensation, and compensation failure.

- [ ] **Step 2: Implement `refundDonation(...)`**

The service validates first, pays the player wallet through `economy.deposit`, records the refund only after payout succeeds, and attempts `economy.withdraw` compensation if ledger recording fails.

- [ ] **Step 3: Verify and commit**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.service.ServerBankServiceTest
```

Commit:

```powershell
git commit -m "Add server bank refund service"
```

### Task 5: Admin Commands And Dialogs

**Files:**
- Modify: `VaultCommand`
- Create: `ServerBankHistoryDialog`
- Modify: `HavenVaultPlugin`
- Modify: `GuiSettings`
- Test: command tests and dialog helper tests

- [ ] **Step 1: Add command tests**

Assert tab completion includes `deposits`, `transactions`, and `refund`; refund requires a reason; console senders get text output; player senders open dialogs.

- [ ] **Step 2: Implement commands**

Add:

```text
/vault admin serverbank deposits
/vault admin serverbank transactions
/vault admin serverbank refund <transaction-id> <reason>
```

- [ ] **Step 3: Implement admin dialogs**

Use multi-action dialogs with one row per history record. Refundable deposit rows open a confirmation dialog. Confirm calls the same service method as command refunds.

- [ ] **Step 4: Verify and commit**

Run command/dialog focused tests and commit:

```powershell
git commit -m "Add server bank admin history dialogs"
```

### Task 6: Full Verification And PR

**Files:**
- All modified files.

- [ ] **Step 1: Run full verification**

```powershell
.\gradlew.bat -PuseMavenLocal=true test build
git diff --check
```

- [ ] **Step 2: Push and open draft PR**

```powershell
git push -u origin codex/serverbank-phase-3
```

Open a draft PR noting that the branch is based on PR #37 until #37 merges.

---

## Self-Review

- Spec coverage: player contribution history, admin history, refund persistence, refund service, dialog confirmation, config/messages/gui defaults, and idempotency are mapped to tasks.
- Scope: voting, event actions, reward queues, rerolls, and temporary modifiers are intentionally excluded.
- Type consistency: service and repository names match current server-bank package conventions.
- Placeholder scan: no TBD/TODO placeholders remain.
