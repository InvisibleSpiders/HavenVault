# Server Bank Phase 2 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add server-bank milestones, milestone interest bonuses, upward/downward milestone announcements, a player-facing server-bank dialog, and direct bank-balance donations into the server bank.

**Architecture:** Keep milestone calculation pure in a small registry/model package. Extend `ServerBankService` to coordinate bank-funded ledger donations and milestone-crossing detection. Keep Paper dialog code in `dialog/` and all visible text configurable through `gui.yml` and `messages.yml`.

**Tech Stack:** Java 21, Paper dialogs, HavenVault bank/server-bank repositories, Bukkit permissions/broadcasts, YAML config, JUnit 5, AssertJ, Mockito.

---

## Scope Boundary

Included:

- milestone config parsing
- active/next milestone calculation
- server-bank milestone interest bonus on login accrual
- `havenvault.serverbank.exempt.interest`
- milestone announcement when a ledger mutation reaches a higher milestone tier
- milestone announcement when a ledger mutation drops below the current milestone tier
- `/serverbank` opening a Paper dialog for players
- `/bank` button to open the server-bank dialog
- bank-balance-funded donation dialog with percentage, custom, all, and top-up-to-next-milestone actions

Deferred:

- voting
- event actions
- reward queues
- rerolls
- admin refund/history dialogs
- queued claims

## File Structure

Create:

- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankMilestone.java`: immutable milestone definition.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankMilestoneSnapshot.java`: active/next milestone calculation result for a balance.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankMilestones.java`: config parser and pure milestone lookup.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankMilestoneChange.java`: describes upward or downward active milestone changes.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankLedgerResult.java`: service result value containing new balance and optional milestone change.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/dialog/ServerBankDialog.java`: player server-bank Paper dialog and bank-funded donation actions.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankMilestonesTest.java`: pure milestone tests.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/dialog/ServerBankDialogTest.java`: dialog helper/config tests.

Modify:

- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/bank/BankInterestEngine.java`: add additional-rate overload.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/BankServiceImpl.java`: add `accrueForLogin(UUID, BigDecimal)` overload.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/bank/BankLoginListener.java`: compute milestone bonus, respect exemption, and pass bonus to accrual.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/ServerBankService.java`: inject bank repository and milestones; add bank-funded donation, detailed wallet donation, and detailed admin adjustment results.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/command/ServerBankCommand.java`: no-arg player command opens dialog; wallet donation announces milestone crossings.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/command/VaultCommand.java`: admin server-bank adjustments announce milestone drops or gains.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/dialog/BankDialog.java`: show server-bank bonus lines and add server-bank button.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/menu/GuiSettings.java`: add server-bank dialog and bank bonus settings.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/HavenVaultPlugin.java`: wire milestones, service constructor, listener, command, and dialogs.
- `havenvault-plugin/src/main/resources/config.yml`: add default milestone definitions.
- `havenvault-plugin/src/main/resources/gui.yml`: add bank server-bank button/bonus lines and server-bank dialog text.
- `havenvault-plugin/src/main/resources/messages.yml`: add transfer and milestone announcement messages.
- `havenvault-plugin/src/main/resources/plugin.yml`: add `havenvault.serverbank.exempt.interest`.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/bank/BankInterestEngineTest.java`: additional-rate tests.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/BankServiceImplTest.java`: accrual with bonus tests.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/ServerBankServiceTest.java`: bank-funded donation and compensation tests.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/PluginDescriptorTest.java`: defaults/permission/message coverage.

---

### Task 1: Milestone Model And Config Parser

**Files:**

- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankMilestone.java`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankMilestoneSnapshot.java`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankMilestones.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankMilestonesTest.java`
- Modify: `havenvault-plugin/src/main/resources/config.yml`

- [ ] **Step 1: Write failing milestone tests**

Create `ServerBankMilestonesTest.java`:

```java
package dev.invisiblespiders.havenvault.plugin.serverbank;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ServerBankMilestonesTest {
    @Test
    void snapshotFindsActiveAndNextMilestone() {
        ServerBankMilestones milestones = ServerBankMilestones.from(config(), Logger.getLogger("test"));

        ServerBankMilestoneSnapshot snapshot = milestones.snapshot(new BigDecimal("125000.00"));

        assertThat(snapshot.active().map(ServerBankMilestone::id)).contains("community-i");
        assertThat(snapshot.next().map(ServerBankMilestone::id)).contains("community-ii");
        assertThat(snapshot.remainingToNext()).contains(new BigDecimal("375000.00"));
        assertThat(snapshot.activeBonus()).isEqualByComparingTo(new BigDecimal("0.0010"));
    }

    @Test
    void snapshotBeforeFirstMilestoneHasNoActiveAndFullRemaining() {
        ServerBankMilestones milestones = ServerBankMilestones.from(config(), Logger.getLogger("test"));

        ServerBankMilestoneSnapshot snapshot = milestones.snapshot(new BigDecimal("25000.00"));

        assertThat(snapshot.active()).isEmpty();
        assertThat(snapshot.next().map(ServerBankMilestone::id)).contains("community-i");
        assertThat(snapshot.remainingToNext()).contains(new BigDecimal("75000.00"));
        assertThat(snapshot.activeBonus()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void snapshotAfterFinalMilestoneHasNoNextGoal() {
        ServerBankMilestones milestones = ServerBankMilestones.from(config(), Logger.getLogger("test"));

        ServerBankMilestoneSnapshot snapshot = milestones.snapshot(new BigDecimal("750000.00"));

        assertThat(snapshot.active().map(ServerBankMilestone::id)).contains("community-ii");
        assertThat(snapshot.next()).isEmpty();
        assertThat(snapshot.remainingToNext()).isEmpty();
    }

    @Test
    void skipsInvalidMilestones() {
        YamlConfiguration config = config();
        config.set("server-bank.milestones.bad.amount", "-1.00");
        config.set("server-bank.milestones.bad.interest-bonus", "0.0050");

        ServerBankMilestones milestones = ServerBankMilestones.from(config, Logger.getLogger("test"));

        assertThat(milestones.all()).extracting(ServerBankMilestone::id)
            .containsExactly("community-i", "community-ii");
    }

    private static YamlConfiguration config() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("server-bank.milestones.community-i.display-name", "Community Fund I");
        config.set("server-bank.milestones.community-i.amount", "100000.00");
        config.set("server-bank.milestones.community-i.interest-bonus", "0.0010");
        config.set("server-bank.milestones.community-ii.display-name", "Community Fund II");
        config.set("server-bank.milestones.community-ii.amount", "500000.00");
        config.set("server-bank.milestones.community-ii.interest-bonus", "0.0025");
        return config;
    }
}
```

- [ ] **Step 2: Run the milestone tests to verify RED**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankMilestonesTest
```

Expected: compilation fails because milestone classes do not exist.

- [ ] **Step 3: Implement milestone records**

Create `ServerBankMilestone.java`:

```java
package dev.invisiblespiders.havenvault.plugin.serverbank;

import java.math.BigDecimal;
import java.util.Objects;

public record ServerBankMilestone(
    String id,
    String displayName,
    BigDecimal amount,
    BigDecimal interestBonus
) {
    public ServerBankMilestone {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(interestBonus, "interestBonus");
    }
}
```

Create `ServerBankMilestoneSnapshot.java`:

```java
package dev.invisiblespiders.havenvault.plugin.serverbank;

import java.math.BigDecimal;
import java.util.Optional;

public record ServerBankMilestoneSnapshot(
    Optional<ServerBankMilestone> active,
    Optional<ServerBankMilestone> next,
    Optional<BigDecimal> remainingToNext
) {
    public BigDecimal activeBonus() {
        return active.map(ServerBankMilestone::interestBonus).orElse(BigDecimal.ZERO);
    }
}
```

- [ ] **Step 4: Implement `ServerBankMilestones`**

Create `ServerBankMilestones.java`:

```java
package dev.invisiblespiders.havenvault.plugin.serverbank;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

public final class ServerBankMilestones {
    private final List<ServerBankMilestone> milestones;

    private ServerBankMilestones(List<ServerBankMilestone> milestones) {
        this.milestones = List.copyOf(milestones);
    }

    public static ServerBankMilestones empty() {
        return new ServerBankMilestones(List.of());
    }

    public static ServerBankMilestones from(FileConfiguration config, Logger logger) {
        ConfigurationSection root = config.getConfigurationSection("server-bank.milestones");
        if (root == null) return empty();
        List<ServerBankMilestone> parsed = new ArrayList<>();
        for (String id : root.getKeys(false)) {
            ConfigurationSection sec = root.getConfigurationSection(id);
            if (sec == null) continue;
            try {
                BigDecimal amount = new BigDecimal(sec.getString("amount", "0"));
                BigDecimal bonus = new BigDecimal(sec.getString("interest-bonus", "0"));
                if (amount.compareTo(BigDecimal.ZERO) <= 0 || bonus.compareTo(BigDecimal.ZERO) < 0) {
                    logger.warning("Skipping invalid server-bank milestone " + id + ": amount must be positive and bonus non-negative.");
                    continue;
                }
                parsed.add(new ServerBankMilestone(
                    id,
                    sec.getString("display-name", id),
                    amount,
                    bonus
                ));
            } catch (NumberFormatException exception) {
                logger.warning("Skipping invalid server-bank milestone " + id + ": " + exception.getMessage());
            }
        }
        parsed.sort(Comparator.comparing(ServerBankMilestone::amount));
        return new ServerBankMilestones(parsed);
    }

    public List<ServerBankMilestone> all() {
        return milestones;
    }

    public ServerBankMilestoneSnapshot snapshot(BigDecimal balance) {
        ServerBankMilestone active = null;
        ServerBankMilestone next = null;
        for (ServerBankMilestone milestone : milestones) {
            if (milestone.amount().compareTo(balance) <= 0) {
                active = milestone;
            } else {
                next = milestone;
                break;
            }
        }
        Optional<BigDecimal> remaining = Optional.ofNullable(next)
            .map(milestone -> milestone.amount().subtract(balance).max(BigDecimal.ZERO));
        return new ServerBankMilestoneSnapshot(
            Optional.ofNullable(active),
            Optional.ofNullable(next),
            remaining
        );
    }
}
```

- [ ] **Step 5: Add default milestone config**

Append under `server-bank:` in `config.yml`:

```yaml
  milestones:
    community-i:
      display-name: "Community Fund I"
      amount: "100000.00"
      interest-bonus: "0.0010"
    community-ii:
      display-name: "Community Fund II"
      amount: "500000.00"
      interest-bonus: "0.0025"
```

- [ ] **Step 6: Run milestone tests to verify GREEN**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankMilestonesTest
```

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 7: Commit milestone model**

Run:

```powershell
git add havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankMilestonesTest.java havenvault-plugin/src/main/resources/config.yml
git commit -m "Add server bank milestones"
```

---

### Task 2: Apply Milestone Interest On Login

**Files:**

- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/bank/BankInterestEngine.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/BankServiceImpl.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/bank/BankLoginListener.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/HavenVaultPlugin.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/bank/BankInterestEngineTest.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/BankServiceImplTest.java`
- Modify: `havenvault-plugin/src/main/resources/plugin.yml`

- [ ] **Step 1: Write failing engine test for additional milestone rate**

Add to `BankInterestEngineTest`:

```java
@Test
void additionalRateAddsToPersonalRateAfterPersonalMaxRate() {
    LocalDate today = LocalDate.of(2026, 6, 10);
    BankInterestEngine engine = engineFor(today);
    BankAccountRecord acc = account(new BigDecimal("1000.00"), 40,
        new BigDecimal("0.0400"), LocalDate.of(2026, 6, 9));

    AccrualResult result = engine.compute(acc, new BigDecimal("0.0025"));

    assertThat(result.newRateModifier()).isEqualByComparingTo(new BigDecimal("0.0400"));
    assertThat(result.interest()).isEqualByComparingTo(new BigDecimal("52.50"));
}
```

- [ ] **Step 2: Run engine test to verify RED**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.bank.BankInterestEngineTest
```

Expected: compilation fails because `compute(BankAccountRecord, BigDecimal)` does not exist.

- [ ] **Step 3: Add engine overload**

Modify `BankInterestEngine`:

```java
public AccrualResult compute(BankAccountRecord account) {
    return compute(account, BigDecimal.ZERO);
}

public AccrualResult compute(BankAccountRecord account, BigDecimal additionalRate) {
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(additionalRate, "additionalRate");
    LocalDate today = LocalDate.now(clock.withZone(config.zoneId()));
    if (account.lastAccrualDate().map(d -> !d.isBefore(today)).orElse(false)) {
        return noAccrual(account, today);
    }

    int missedDays = computeMissedDays(account.lastAccrualDate().orElse(null), today);
    int cappedMissedDays = Math.min(missedDays, config.maxOfflineAccrualDays());

    int newStreak = applyMissedDayPenalty(account.streakDays(), cappedMissedDays);
    newStreak = newStreak + 1;

    BigDecimal newRateModifier = applyMissedDayPenaltyToRate(
        account.rateModifier(), cappedMissedDays);
    newRateModifier = newRateModifier.add(config.streakStep());
    BigDecimal maxModifier = config.maxRate().subtract(config.baseRate());
    newRateModifier = newRateModifier.min(maxModifier).max(BigDecimal.ZERO);

    BigDecimal effectiveRate = config.baseRate()
        .add(newRateModifier)
        .add(additionalRate.max(BigDecimal.ZERO));
    BigDecimal interest = account.balance()
        .multiply(effectiveRate)
        .setScale(2, RoundingMode.HALF_UP);
    interest = interest.min(config.dailyInterestCap());
    BigDecimal headroom = config.maxBalance().subtract(account.balance());
    interest = interest.min(headroom).max(BigDecimal.ZERO);

    return new AccrualResult(interest, newStreak, newRateModifier, today);
}
```

Move the current body of `compute(account)` into the overload rather than duplicating logic.

- [ ] **Step 4: Add service overload**

Modify `BankServiceImpl`:

```java
@Override
public VaultResult<BankAccountView> accrueForLogin(UUID playerId) {
    return accrueForLogin(playerId, BigDecimal.ZERO);
}

public VaultResult<BankAccountView> accrueForLogin(UUID playerId, BigDecimal additionalRate) {
    Objects.requireNonNull(playerId, "playerId");
    Objects.requireNonNull(additionalRate, "additionalRate");
    if (repository == null) return persistenceFailure();
    try {
        BankAccountRecord account = repository.getOrCreate(playerId);
        AccrualResult accrual = interestEngine.compute(account, additionalRate);
        BankAccountRecord updated = repository.applyAccrual(
            playerId,
            accrual.interest(),
            accrual.newStreakDays(),
            accrual.newRateModifier(),
            accrual.accrualDate()
        );
        return VaultResult.success(toView(updated));
    } catch (SQLException | RuntimeException e) {
        return bankError(e);
    }
}
```

- [ ] **Step 5: Update login listener**

Change `BankLoginListener` constructor to accept:

```java
BankServiceImpl bankService,
ServerBankService serverBankService,
MoneyFormatter moneyFormatter,
Messages messages
```

In `onPlayerJoin`:

```java
BigDecimal bonus = player.hasPermission("havenvault.serverbank.exempt.interest")
    ? BigDecimal.ZERO
    : serverBankService.milestoneSnapshot().activeBonus();
VaultResult<BankAccountView> result =
    bankService.accrueForLogin(player.getUniqueId(), bonus);
```

Import:

```java
import dev.invisiblespiders.havenvault.plugin.service.BankServiceImpl;
import dev.invisiblespiders.havenvault.plugin.service.ServerBankService;
```

- [ ] **Step 6: Wire listener and permission**

In `HavenVaultPlugin`, construct milestones before services:

```java
ServerBankMilestones serverBankMilestones = ServerBankMilestones.from(getConfig(), getLogger());
ServerBankService serverBankService =
    new ServerBankService(serverBankRepository, bankRepository, economyService, serverBankMilestones);
```

Update listener registration:

```java
new BankLoginListener(bankService, serverBankService, moneyFormatter, messagesService)
```

Add to `plugin.yml`:

```yaml
  havenvault.serverbank.exempt.interest:
    description: Exempts a player from server-bank milestone interest bonuses.
    default: false
```

- [ ] **Step 7: Run focused tests**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.bank.BankInterestEngineTest --tests dev.invisiblespiders.havenvault.plugin.service.BankServiceImplTest
```

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 8: Commit interest work**

Run:

```powershell
git add havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/bank/BankInterestEngine.java havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/BankServiceImpl.java havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/bank/BankLoginListener.java havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/HavenVaultPlugin.java havenvault-plugin/src/main/resources/plugin.yml havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/bank/BankInterestEngineTest.java havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/BankServiceImplTest.java
git commit -m "Apply server bank milestone interest"
```

---

### Task 3: Bank-Funded Donations And Milestone Announcements

**Files:**

- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankMilestoneChange.java`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankLedgerResult.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/ServerBankService.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/command/ServerBankCommand.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/text/Messages.java`
- Modify: `havenvault-plugin/src/main/resources/messages.yml`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/ServerBankServiceTest.java`

- [ ] **Step 1: Write failing service tests**

Add to `ServerBankServiceTest`:

```java
@Test
void donateFromBankWithdrawsBankBalanceAndIncreasesServerBank() throws Exception {
    bankRepository.applyDeposit(PLAYER_ID, new BigDecimal("100.00"));

    VaultResult<ServerBankLedgerResult> result =
        service.donateFromBank(PLAYER_ID, "SpiderFriend", new BigDecimal("40.00"));

    assertThat(result.succeeded()).isTrue();
    assertThat(result.value().orElseThrow().balance().balance())
        .isEqualByComparingTo(new BigDecimal("40.00"));
    assertThat(bankRepository.getOrCreate(PLAYER_ID).balance())
        .isEqualByComparingTo(new BigDecimal("60.00"));
    verifyNoMoreInteractions(economy);
}

@Test
void donateFromBankRejectsAmountsAboveBankBalance() throws Exception {
    bankRepository.applyDeposit(PLAYER_ID, new BigDecimal("10.00"));

    VaultResult<ServerBankLedgerResult> result =
        service.donateFromBank(PLAYER_ID, "SpiderFriend", new BigDecimal("40.00"));

    assertThat(result.succeeded()).isFalse();
    assertThat(result.failure()).contains(VaultFailure.INSUFFICIENT_FUNDS);
    assertThat(repository.balance().balance()).isEqualByComparingTo(BigDecimal.ZERO);
}

@Test
void adjustDetailedReportsMilestoneDropWhenBalanceFallsBelowTier() {
    service.adjust(new BigDecimal("125000.00"), "Console", "seed");

    VaultResult<ServerBankLedgerResult> result =
        service.adjustDetailed(new BigDecimal("-50000.00"), "Console", "event cost");

    assertThat(result.succeeded()).isTrue();
    ServerBankMilestoneChange change = result.value().orElseThrow().milestoneChange().orElseThrow();
    assertThat(change.decreased()).isTrue();
    assertThat(change.previous().map(ServerBankMilestone::id)).contains("community-i");
    assertThat(change.current()).isEmpty();
}
```

In `setUp`, add:

```java
private BankAccountRepository bankRepository;
bankRepository = new BankAccountRepository(dataSource);
service = new ServerBankService(repository, bankRepository, economy, ServerBankMilestones.from(config(), Logger.getLogger("test")));
```

Also execute the V3 bank migration before V5 in the test setup.

Add this helper to `ServerBankServiceTest`:

```java
private static YamlConfiguration config() {
    YamlConfiguration config = new YamlConfiguration();
    config.set("server-bank.milestones.community-i.display-name", "Community Fund I");
    config.set("server-bank.milestones.community-i.amount", "100000.00");
    config.set("server-bank.milestones.community-i.interest-bonus", "0.0010");
    return config;
}
```

- [ ] **Step 2: Run service tests to verify RED**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.service.ServerBankServiceTest
```

Expected: compilation fails because `donateFromBank`, `ServerBankLedgerResult`, and `ServerBankMilestoneChange` do not exist.

- [ ] **Step 3: Add ledger result records**

Create `ServerBankMilestoneChange.java`:

```java
package dev.invisiblespiders.havenvault.plugin.serverbank;

import java.util.Optional;

public record ServerBankMilestoneChange(
    Optional<ServerBankMilestone> previous,
    Optional<ServerBankMilestone> current
) {
    public boolean increased() {
        return current.map(ServerBankMilestone::amount).orElse(java.math.BigDecimal.ZERO)
            .compareTo(previous.map(ServerBankMilestone::amount).orElse(java.math.BigDecimal.ZERO)) > 0;
    }

    public boolean decreased() {
        return current.map(ServerBankMilestone::amount).orElse(java.math.BigDecimal.ZERO)
            .compareTo(previous.map(ServerBankMilestone::amount).orElse(java.math.BigDecimal.ZERO)) < 0;
    }
}
```

Create `ServerBankLedgerResult.java`:

```java
package dev.invisiblespiders.havenvault.plugin.serverbank;

import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
import java.util.Optional;

public record ServerBankLedgerResult(
    ServerBankBalanceRecord balance,
    Optional<ServerBankMilestoneChange> milestoneChange
) {}
```

- [ ] **Step 4: Extend `ServerBankService` constructor and methods**

Add fields:

```java
private final BankAccountRepository bankRepository;
private final ServerBankMilestones milestones;
```

Update constructor:

```java
public ServerBankService(
    ServerBankRepository repository,
    BankAccountRepository bankRepository,
    HavenEconomyService economy,
    ServerBankMilestones milestones
) {
    this.repository = Objects.requireNonNull(repository, "repository");
    this.bankRepository = Objects.requireNonNull(bankRepository, "bankRepository");
    this.economy = economy;
    this.milestones = Objects.requireNonNull(milestones, "milestones");
}
```

Update all production and test call sites to use the full constructor. Do not keep a compatibility constructor, because bank-funded donations must fail at construction time if the bank repository was not wired.

Add:

```java
public ServerBankMilestoneSnapshot milestoneSnapshot() {
    return balance().value()
        .map(ServerBankBalanceRecord::balance)
        .map(milestones::snapshot)
        .orElseGet(() -> milestones.snapshot(BigDecimal.ZERO));
}

public VaultResult<ServerBankLedgerResult> donateDetailed(UUID playerId, String playerName, BigDecimal amount) {
    ServerBankMilestoneSnapshot before = milestoneSnapshot();
    VaultResult<ServerBankBalanceRecord> result = donate(playerId, playerName, amount);
    if (!result.succeeded()) {
        return VaultResult.failure(result.failure().orElse(VaultFailure.STORAGE_ERROR), result.message());
    }
    ServerBankBalanceRecord balance = result.value().orElseThrow();
    ServerBankMilestoneSnapshot after = milestones.snapshot(balance.balance());
    return VaultResult.success(new ServerBankLedgerResult(balance, milestoneChange(before, after)));
}

public VaultResult<ServerBankLedgerResult> donateFromBank(UUID playerId, String playerName, BigDecimal amount) {
    Objects.requireNonNull(playerId, "playerId");
    Objects.requireNonNull(playerName, "playerName");
    Objects.requireNonNull(amount, "amount");
    if (bankRepository == null) {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Bank persistence is not initialized.");
    }
    BigDecimal normalizedAmount = amount.setScale(2, RoundingMode.HALF_UP);
    if (normalizedAmount.compareTo(BigDecimal.ZERO) <= 0) {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Amount must be positive.");
    }
    ServerBankMilestoneSnapshot before = milestoneSnapshot();
    try {
        bankRepository.applyWithdrawal(playerId, normalizedAmount);
        try {
            ServerBankBalanceRecord balance =
                repository.recordDonation(playerId, playerName, normalizedAmount, "bank-transfer");
            ServerBankMilestoneSnapshot after = milestones.snapshot(balance.balance());
            return VaultResult.success(new ServerBankLedgerResult(balance, milestoneChange(before, after)));
        } catch (SQLException | RuntimeException ledgerFailure) {
            try {
                bankRepository.applyDeposit(playerId, normalizedAmount);
            } catch (SQLException | RuntimeException compensationFailure) {
                ledgerFailure.addSuppressed(compensationFailure);
                return VaultResult.failure(VaultFailure.STORAGE_ERROR,
                    ledgerFailure.getMessage() + " Bank compensation failed; staff must reconcile.");
            }
            return serverBankError(ledgerFailure);
        }
    } catch (InsufficientBankBalanceException e) {
        return VaultResult.failure(VaultFailure.INSUFFICIENT_FUNDS, e.getMessage());
    } catch (SQLException | RuntimeException e) {
        return serverBankError(e);
    }
}

public VaultResult<ServerBankLedgerResult> adjustDetailed(BigDecimal amount, String actorName, String reason) {
    ServerBankMilestoneSnapshot before = milestoneSnapshot();
    VaultResult<ServerBankBalanceRecord> result = adjust(amount, actorName, reason);
    if (!result.succeeded()) {
        return VaultResult.failure(result.failure().orElse(VaultFailure.STORAGE_ERROR), result.message());
    }
    ServerBankBalanceRecord balance = result.value().orElseThrow();
    ServerBankMilestoneSnapshot after = milestones.snapshot(balance.balance());
    return VaultResult.success(new ServerBankLedgerResult(balance, milestoneChange(before, after)));
}
```

Add helper:

```java
private static Optional<ServerBankMilestoneChange> milestoneChange(
    ServerBankMilestoneSnapshot before,
    ServerBankMilestoneSnapshot after
) {
    Optional<ServerBankMilestone> previous = before.active();
    Optional<ServerBankMilestone> current = after.active();
    if (previous.map(ServerBankMilestone::id).equals(current.map(ServerBankMilestone::id))) {
        return Optional.empty();
    }
    return Optional.of(new ServerBankMilestoneChange(previous, current));
}
```

- [ ] **Step 5: Add message broadcast helper**

Add to `Messages`:

```java
public Component component(String path, String fallback, Map<String, String> vars) {
    return formatter.component(null, template(path, fallback), vars);
}
```

Do not add a hard Bukkit dependency to `Messages`; the caller should decide where to send/broadcast.

- [ ] **Step 6: Update player and admin server-bank commands to announce milestone changes**

Change `ServerBankCommand` constructor to accept `org.bukkit.Server`, `MoneyFormatter`, and use `donateDetailed`.

After a successful donation:

```java
result.value().ifPresent(ledgerResult -> {
    ServerBankBalanceRecord balance = ledgerResult.balance();
    messages.send(player, "server-bank.deposit-success", "...", vars);
    announceMilestoneChange(ledgerResult.milestoneChange());
});
```

Add a shared announcement helper that can be reused by `ServerBankDialog` and `VaultCommand`:

```java
public static void announceMilestoneChange(
    Server server,
    Messages messages,
    Optional<ServerBankMilestoneChange> change
) {
    change.ifPresent(value -> {
        if (value.increased()) {
            value.current().ifPresent(milestone -> server.broadcast(messages.component(
                "server-bank.milestone-reached",
                "&6Server Bank milestone reached: &f{milestone}&6! Everyone earned &f{milestone_bonus_percent}%&6 bonus bank interest.",
                milestoneVars(milestone, value.current())
            )));
        } else if (value.decreased()) {
            ServerBankMilestone lost = value.previous().orElseThrow();
            server.broadcast(messages.component(
                "server-bank.milestone-lost",
                "&cServer Bank dropped below &f{milestone}&c. Current server-bank bonus: &f{current_bonus_percent}%&c.",
                milestoneVars(lost, value.current())
            ));
        }
    });
}
```

Change `VaultCommand#handleAdminServerBankAdjustment(...)` to call `serverBankService.adjustDetailed(...)` instead of `adjust(...)`, send the existing admin response from `ledgerResult.balance()`, then call the same announcement helper. This is what announces drops caused by admin removals in Phase 2. Future vote/event cost deductions should use the same detailed result pattern.

Use `MoneyFormatter` for amount/balance placeholders and a `percent` helper for bonus placeholders:

```java
private static String percent(BigDecimal rate) {
    return rate.multiply(BigDecimal.valueOf(100)).stripTrailingZeros().toPlainString();
}

private static Map<String, String> milestoneVars(
    ServerBankMilestone milestone,
    Optional<ServerBankMilestone> current
) {
    return Map.of(
        "milestone", milestone.displayName(),
        "milestone_bonus", milestone.interestBonus().toPlainString(),
        "milestone_bonus_percent", percent(milestone.interestBonus()),
        "current_milestone", current.map(ServerBankMilestone::displayName).orElse("None"),
        "current_bonus", current.map(ServerBankMilestone::interestBonus).orElse(BigDecimal.ZERO).toPlainString(),
        "current_bonus_percent", percent(current.map(ServerBankMilestone::interestBonus).orElse(BigDecimal.ZERO))
    );
}
```

- [ ] **Step 7: Add messages**

Add to `messages.yml`:

```yaml
server-bank:
  insufficient-bank: "&cInsufficient bank balance."
  bank-transfer-success: "&aMoved &f{amount}&a from your bank to the server bank. Server bank: &f{server_bank_balance}"
  milestone-reached: "&6Server Bank milestone reached: &f{milestone}&6! Everyone earned &f{milestone_bonus_percent}%&6 bonus bank interest."
  milestone-lost: "&cServer Bank dropped below &f{milestone}&c. Current server-bank bonus: &f{current_bonus_percent}%&c."
```

- [ ] **Step 8: Run service tests**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.service.ServerBankServiceTest
```

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 9: Commit service and announcements**

Run:

```powershell
git add havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankMilestoneChange.java havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/ServerBankLedgerResult.java havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/ServerBankService.java havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/command/ServerBankCommand.java havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/command/VaultCommand.java havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/text/Messages.java havenvault-plugin/src/main/resources/messages.yml havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/ServerBankServiceTest.java
git commit -m "Add server bank funded donations"
```

---

### Task 4: Server-Bank Dialog And Bank Dialog Entry Point

**Files:**

- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/dialog/ServerBankDialog.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/dialog/BankDialog.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/command/ServerBankCommand.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/menu/GuiSettings.java`
- Modify: `havenvault-plugin/src/main/resources/gui.yml`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/dialog/ServerBankDialogTest.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/dialog/BankDialogTest.java`

- [ ] **Step 1: Write failing dialog helper tests**

Create `ServerBankDialogTest.java`:

```java
package dev.invisiblespiders.havenvault.plugin.dialog;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ServerBankDialogTest {
    @Test
    void topUpAmountIsAvailableOnlyWhenBankCanCoverRemainingGoal() {
        assertThat(ServerBankDialog.topUpAmount(
            new BigDecimal("100.00"),
            Optional.of(new BigDecimal("75.00"))
        )).contains(new BigDecimal("75.00"));

        assertThat(ServerBankDialog.topUpAmount(
            new BigDecimal("50.00"),
            Optional.of(new BigDecimal("75.00"))
        )).isEmpty();
    }

    @Test
    void percentPresetUsesPlayerBankBalance() {
        assertThat(ServerBankDialog.pct(new BigDecimal("99.99"), 25))
            .isEqualByComparingTo(new BigDecimal("24.99"));
    }
}
```

- [ ] **Step 2: Run dialog tests to verify RED**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.dialog.ServerBankDialogTest
```

Expected: compilation fails because `ServerBankDialog` does not exist.

- [ ] **Step 3: Extend `GuiSettings`**

Add `ServerBankDialogSettings serverBankDialog` to `GuiSettings`.

Create nested class:

```java
public static final class ServerBankDialogSettings {
    public final String title;
    public final List<String> bodyLines;
    public final String donateTitle;
    public final String bankBalanceLine;
    public final String serverBalanceLine;
    public final String activeMilestoneLine;
    public final String nextMilestoneLine;
    public final String remainingLine;
    public final String topUpLabel;
    public final String topUpUnavailableLine;
    public final String donateLabel;
    public final String backLabel;
    public final String confirmLabel;
    public final String customAmountLabel;
    public final String presetAllLabel;
    private final TextFormatter formatter;

    private ServerBankDialogSettings(ConfigurationSection sec, TextFormatter formatter) {
        this.title = str(sec, "title", "Server Bank");
        List<String> body = sec != null ? sec.getStringList("body-lines") : List.of();
        this.bodyLines = body.isEmpty()
            ? List.of(
                "&7Your bank: &f{bank_balance}",
                "&7Server bank: &f{server_bank_balance}",
                "&7Active milestone: &f{active_milestone}",
                "&7Next milestone: &f{next_milestone}",
                "&7Remaining: &f{remaining}"
            )
            : body;
        this.donateTitle = str(sec, "donate-title", "Donate From Bank");
        this.bankBalanceLine = str(sec, "bank-balance-line", "Your bank: {bank_balance}");
        this.serverBalanceLine = str(sec, "server-balance-line", "Server bank: {server_bank_balance}");
        this.activeMilestoneLine = str(sec, "active-milestone-line", "Active milestone: {active_milestone}");
        this.nextMilestoneLine = str(sec, "next-milestone-line", "Next milestone: {next_milestone}");
        this.remainingLine = str(sec, "remaining-line", "Remaining: {remaining}");
        this.topUpLabel = str(sec, "top-up-label", "Top Up Milestone");
        this.topUpUnavailableLine = str(sec, "top-up-unavailable-line", "Top-up unavailable");
        this.donateLabel = str(sec, "donate-label", "Donate");
        this.backLabel = str(sec, "back-label", "<- Back");
        this.confirmLabel = str(sec, "confirm-label", "Confirm");
        this.customAmountLabel = str(sec, "custom-amount-label", "Custom Amount");
        this.presetAllLabel = str(sec, "preset-all-label", "All");
        this.formatter = formatter;
    }

    public static ServerBankDialogSettings from(ConfigurationSection sec, TextFormatter formatter) {
        return new ServerBankDialogSettings(sec, formatter);
    }

    public Component component(Player viewer, String template, Map<String, String> vars) {
        return formatter.component(viewer, template, vars);
    }
}
```

Also add fields to `BankDialogSettings`:

```java
public final String serverBankLabel;
public final String serverBankBonusLine;
public final String serverBankNoBonusLine;
public final String serverBankExemptLine;
public final String totalInterestLine;
```

With defaults:

```java
this.serverBankLabel = str(sec, "server-bank-label", "Server Bank");
this.serverBankBonusLine = str(sec, "server-bank-bonus-line", "Server bank bonus: {server_bank_bonus_percent}%");
this.serverBankNoBonusLine = str(sec, "server-bank-no-bonus-line", "Server bank bonus: none");
this.serverBankExemptLine = str(sec, "server-bank-exempt-line", "Server bank bonus: exempt");
this.totalInterestLine = str(sec, "total-interest-line", "Total interest: {total_rate_percent}%");
```

- [ ] **Step 4: Add `ServerBankDialog`**

Create `ServerBankDialog.java` with:

```java
public final class ServerBankDialog {
    private static final String AMOUNT_KEY = "amount";

    public static void show(
        Player player,
        BankServiceImpl bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        ServerBankService serverBankService,
        MoneyFormatter moneyFormatter,
        UpgradeRegistry upgradeRegistry,
        GuiSettings.BankDialogSettings bankSettings,
        GuiSettings.ServerBankDialogSettings settings,
        Messages messages
    ) {
        BankAccountView account = bankService.account(player.getUniqueId());
        ServerBankBalanceRecord balance = serverBankService.balance()
            .value().orElse(new ServerBankBalanceRecord(BigDecimal.ZERO, java.time.Instant.EPOCH));
        ServerBankMilestoneSnapshot snapshot = serverBankService.milestoneSnapshot();
        Map<String, String> vars = vars(moneyFormatter, account.balance(), balance.balance(), snapshot);

        List<DialogBody> body = settings.bodyLines.stream()
            .map(line -> DialogBody.plainMessage(settings.component(player, line, vars)))
            .toList();

        ActionButton donateBtn = ActionButton.builder(
                settings.component(player, settings.donateLabel, Map.of()).color(NamedTextColor.GREEN))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                showDonate(p, bankService, storageService, economy, serverBankService, moneyFormatter,
                    upgradeRegistry, bankSettings, settings, messages);
            }, BankDialog.oneTimeOpts()))
            .build();

        ActionButton backBtn = ActionButton.builder(settings.component(player, settings.backLabel, Map.of()))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                BankDialog.show(p, bankService, storageService, economy, moneyFormatter,
                    upgradeRegistry, serverBankService, bankSettings, settings, messages);
            }, BankDialog.oneTimeOpts()))
            .build();

        Dialog dialog = Dialog.create(factory -> factory.empty()
            .base(DialogBase.builder(settings.component(player, settings.title, vars))
                .body(body)
                .afterAction(DialogBase.DialogAfterAction.CLOSE)
                .build())
            .type(DialogType.multiAction(List.of(donateBtn), backBtn, 1)));
        player.showDialog(dialog);
    }

    public static void showDonate(
        Player player,
        BankServiceImpl bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        ServerBankService serverBankService,
        MoneyFormatter moneyFormatter,
        UpgradeRegistry upgradeRegistry,
        GuiSettings.BankDialogSettings bankSettings,
        GuiSettings.ServerBankDialogSettings settings,
        Messages messages
    ) {
        BankAccountView account = bankService.account(player.getUniqueId());
        ServerBankBalanceRecord balance = serverBankService.balance()
            .value().orElse(new ServerBankBalanceRecord(BigDecimal.ZERO, java.time.Instant.EPOCH));
        ServerBankMilestoneSnapshot snapshot = serverBankService.milestoneSnapshot();
        Optional<BigDecimal> topUp = topUpAmount(account.balance(), snapshot.remainingToNext());

        ActionButton btn10 = presetBtn(player, "10%", pct(account.balance(), 10), bankService,
            storageService, economy, serverBankService, moneyFormatter, upgradeRegistry, bankSettings, settings, messages);
        ActionButton btn25 = presetBtn(player, "25%", pct(account.balance(), 25), bankService,
            storageService, economy, serverBankService, moneyFormatter, upgradeRegistry, bankSettings, settings, messages);
        ActionButton btn50 = presetBtn(player, "50%", pct(account.balance(), 50), bankService,
            storageService, economy, serverBankService, moneyFormatter, upgradeRegistry, bankSettings, settings, messages);
        ActionButton btnAll = presetBtn(player, settings.presetAllLabel, account.balance(), bankService,
            storageService, economy, serverBankService, moneyFormatter, upgradeRegistry, bankSettings, settings, messages);

        List<ActionButton> buttons = new ArrayList<>(List.of(btn10, btn25, btn50, btnAll));
        topUp.ifPresent(amount -> buttons.add(presetBtn(player, settings.topUpLabel, amount, bankService,
            storageService, economy, serverBankService, moneyFormatter, upgradeRegistry, bankSettings, settings, messages)));

        ActionButton confirmBtn = ActionButton.builder(settings.component(player, settings.confirmLabel, Map.of()))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                BigDecimal amount = BankDepositDialog.parseAmount(p, view.getText(AMOUNT_KEY), messages);
                if (amount != null) doDonate(p, amount, bankService, storageService, economy,
                    serverBankService, moneyFormatter,
                    upgradeRegistry, bankSettings, settings, messages);
            }, ClickCallback.Options.builder()
                .uses(ClickCallback.UNLIMITED_USES)
                .lifetime(Duration.ofMinutes(10))
                .build()))
            .build();
        buttons.add(confirmBtn);

        Dialog dialog = Dialog.create(factory -> factory.empty()
            .base(DialogBase.builder(settings.component(player, settings.donateTitle,
                    vars(moneyFormatter, account.balance(), balance.balance(), snapshot)))
                .body(List.of(
                    DialogBody.plainMessage(settings.component(player, settings.bankBalanceLine,
                        moneyFormatter.vars("bank_balance", account.balance()))),
                    DialogBody.plainMessage(settings.component(player, settings.serverBalanceLine,
                        moneyFormatter.vars("server_bank_balance", balance.balance())))
                ))
                .inputs(List.of(DialogInput.text(AMOUNT_KEY,
                    settings.component(player, settings.customAmountLabel, Map.of())).maxLength(20).build()))
                .afterAction(DialogBase.DialogAfterAction.CLOSE)
                .build())
            .type(DialogType.multiAction(buttons, ActionButton.builder(
                settings.component(player, settings.backLabel, Map.of())).build(), 2)));
        player.showDialog(dialog);
    }

    static Optional<BigDecimal> topUpAmount(BigDecimal bankBalance, Optional<BigDecimal> remaining) {
        return remaining.filter(value ->
            value.compareTo(BigDecimal.ZERO) > 0 && bankBalance.compareTo(value) >= 0);
    }

    static BigDecimal pct(BigDecimal base, int percent) {
        return base.multiply(BigDecimal.valueOf(percent))
            .divide(BigDecimal.valueOf(100), 2, RoundingMode.FLOOR);
    }
}
```

`doDonate(...)` should call:

```java
VaultResult<ServerBankLedgerResult> result =
    serverBankService.donateFromBank(player.getUniqueId(), player.getName(), amount);
```

On success send `server-bank.bank-transfer-success`, call the shared milestone announcement helper with `ledgerResult.milestoneChange()`, then reopen the server-bank dialog.

- [ ] **Step 5: Wire `/serverbank` no-arg behavior**

Change `ServerBankCommand` no-arg path:

```java
if (args.length == 0) {
    if (sender instanceof Player player) {
        ServerBankDialog.show(player, bankService, storageService, economy, serverBankService, moneyFormatter,
            upgradeRegistry.get(), bankSettings.get(), serverBankSettings.get(), messages);
    } else {
        handleBalance(sender);
    }
    return true;
}
```

Update constructor dependencies accordingly:

```java
Server server,
BankServiceImpl bankService,
HavenVaultStorageService storageService,
HavenEconomyService economy,
ServerBankService serverBankService,
MoneyFormatter moneyFormatter,
Supplier<UpgradeRegistry> upgradeRegistry,
Supplier<GuiSettings.BankDialogSettings> bankSettings,
Supplier<GuiSettings.ServerBankDialogSettings> serverBankSettings,
Messages messages
```

- [ ] **Step 6: Add server-bank button to `/bank`**

Modify `BankDialog.show(...)` signature to accept:

```java
ServerBankService serverBankService,
GuiSettings.ServerBankDialogSettings serverBankSettings
```

Add button:

```java
ActionButton serverBankBtn = ActionButton.builder(
        settings.component(player, settings.serverBankLabel, Map.of()).color(NamedTextColor.LIGHT_PURPLE))
    .action(DialogAction.customClick((view, audience) -> {
        if (!(audience instanceof Player p)) return;
        ServerBankDialog.show(p, bankService, storageService, economy, serverBankService, moneyFormatter,
            upgradeRegistry, settings, serverBankSettings, messages);
    }, opts))
    .build();
```

Include it in the multi-action list.

Add server-bank bonus body lines using `serverBankService.milestoneSnapshot()`, `player.hasPermission("havenvault.serverbank.exempt.interest")`, and settings lines.

- [ ] **Step 7: Add `gui.yml` defaults**

Under `gui.dialogs.bank`, add:

```yaml
      server-bank-label: "Server Bank"
      server-bank-bonus-line: "Server bank bonus: {server_bank_bonus_percent}%"
      server-bank-no-bonus-line: "Server bank bonus: none"
      server-bank-exempt-line: "Server bank bonus: exempt"
      total-interest-line: "Total interest: {total_rate_percent}%"
```

Under `gui.dialogs`, add:

```yaml
    server-bank:
      title: "Server Bank"
      body-lines:
        - "&7Your bank: &f{bank_balance}"
        - "&7Server bank: &f{server_bank_balance}"
        - "&7Active milestone: &f{active_milestone}"
        - "&7Next milestone: &f{next_milestone}"
        - "&7Remaining: &f{remaining}"
      donate-title: "Donate From Bank"
      donate-label: "Donate"
      bank-balance-line: "Your bank: {bank_balance}"
      server-balance-line: "Server bank: {server_bank_balance}"
      active-milestone-line: "Active milestone: {active_milestone}"
      next-milestone-line: "Next milestone: {next_milestone}"
      remaining-line: "Remaining: {remaining}"
      top-up-label: "Top Up Milestone"
      top-up-unavailable-line: "Top-up unavailable"
      back-label: "<- Back"
      confirm-label: "Confirm"
      custom-amount-label: "Custom Amount"
      preset-all-label: "All"
```

- [ ] **Step 8: Run dialog tests**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.dialog.ServerBankDialogTest --tests dev.invisiblespiders.havenvault.plugin.menu.GuiSettingsPlaceholderTest
```

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 9: Commit dialog work**

Run:

```powershell
git add havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/dialog/ServerBankDialog.java havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/dialog/BankDialog.java havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/command/ServerBankCommand.java havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/menu/GuiSettings.java havenvault-plugin/src/main/resources/gui.yml havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/dialog/ServerBankDialogTest.java
git commit -m "Add server bank player dialog"
```

---

### Task 5: Resource Coverage, Bootstrap, And Full Verification

**Files:**

- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/HavenVaultPlugin.java`
- Modify: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/PluginDescriptorTest.java`
- Modify: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/ConfigMergeTest.java`
- Modify: `README.md`
- Read: `docs/superpowers/specs/2026-06-12-server-bank-phase-2-design.md`

- [ ] **Step 1: Add descriptor/default assertions**

In `PluginDescriptorTest`, add assertions:

```java
assertPermission(pluginDescriptor, "havenvault.serverbank.exempt.interest");
assertThat(config.getConfigurationSection("server-bank.milestones")).isNotNull();
assertMessage(messages, "server-bank.bank-transfer-success");
assertMessage(messages, "server-bank.milestone-reached");
assertMessage(messages, "server-bank.milestone-lost");
```

Add README documentation strings:

```java
"`havenvault.serverbank.exempt.interest`"
"Server bank milestones"
```

- [ ] **Step 2: Update README**

Document:

```markdown
- `/serverbank` opens the server-bank dialog. `/serverbank balance` keeps the text balance output.
- The `/bank` dialog can transfer bank balance directly into the server bank.
- Server-bank milestones can add global bank interest bonuses.
- `havenvault.serverbank.exempt.interest` excludes a player from milestone interest bonuses.
```

- [ ] **Step 3: Finish bootstrap wiring**

In `HavenVaultPlugin`, store:

```java
ServerBankMilestones serverBankMilestones = ServerBankMilestones.from(getConfig(), getLogger());
```

Construct:

```java
ServerBankService serverBankService =
    new ServerBankService(serverBankRepository, bankRepository, economyService, serverBankMilestones);
```

Pass `serverBankService` and `guiRef.get().serverBankDialog` into `BankCommand`, `ServerBankCommand`, and every `BankDialog.show(...)` call site. `UpgradesCommand` should continue receiving `GuiSettings.BankDialogSettings`; only update it if `BankDialog.show(...)` signature changes require the extra server-bank arguments when the upgrades dialog returns to the bank dialog.

- [ ] **Step 4: Run focused resource/bootstrap tests**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.PluginDescriptorTest --tests dev.invisiblespiders.havenvault.plugin.ConfigMergeTest
```

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 5: Run full tests**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true test
```

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 6: Run full build**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true build
```

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 7: Run whitespace check**

Run:

```powershell
git diff --check
```

Expected: no output.

- [ ] **Step 8: Review scope**

Run:

```powershell
git status -sb
git diff --stat origin/main...HEAD
```

Expected changed areas:

- server-bank milestone classes
- bank interest/login accrual
- server-bank service
- bank/server-bank dialogs
- config/gui/messages/plugin descriptor defaults
- tests and README
- the Phase 2 spec and this plan

No voting, event action, reward queue, reroll, or admin refund implementation should be present.

- [ ] **Step 9: Commit final docs/resource updates**

Run:

```powershell
git add README.md havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/HavenVaultPlugin.java havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/PluginDescriptorTest.java havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/ConfigMergeTest.java
git commit -m "Document server bank milestones"
```

- [ ] **Step 10: Push and open PR**

Run:

```powershell
git push -u origin codex/server-bank-phase-2
```

Open a draft PR titled:

```text
[codex] Add server bank milestones and player dialog
```

PR body should include:

- milestones and interest bonus summary
- upward and downward milestone announcement behavior
- `/serverbank` dialog summary
- `/bank` direct bank-to-server-bank transfer summary
- test commands from this task
