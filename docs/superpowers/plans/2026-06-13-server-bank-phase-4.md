# Server Bank Phase 4 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build server-bank voting, configurable event execution, reroll voting, queued rewards, and example events.

**Architecture:** Add a new server-bank voting subsystem beside the existing ledger/refund subsystem. Keep config parsing, vote state, action execution, and reward claiming as separate units with pure testable logic first, then wire them into Bukkit commands, dialogs, listeners, and persistence.

**Tech Stack:** Java 21, Paper dialog API, Bukkit scheduler/listeners, SQLite/JDBC migrations, Bukkit `YamlConfiguration`, Gradle/JUnit/AssertJ/Mockito.

---

## File Map

- Create `havenvault-plugin/src/main/resources/db/havenvault/V7__server_bank_voting.sql`: votes, ballots, executions, reward queue, interest boosts.
- Modify `havenvault-plugin/src/main/resources/db/havenvault/migrations.index`: include V7.
- Modify `havenvault-plugin/src/main/resources/config.yml`: add voting defaults, reward defaults, and example events.
- Modify `havenvault-plugin/src/main/resources/messages.yml`: add vote/admin/reward messages.
- Modify `havenvault-plugin/src/main/resources/gui.yml`: add active vote and vote-history GUI text.
- Modify `havenvault-plugin/src/main/resources/plugin.yml`: add exemption permissions if missing.
- Create package `dev.invisiblespiders.havenvault.plugin.serverbank.vote`: config records, vote service, vote resolver, result types.
- Create package `dev.invisiblespiders.havenvault.plugin.serverbank.event`: event definitions, cost resolver, action definitions, action executor.
- Create package `dev.invisiblespiders.havenvault.plugin.serverbank.reward`: queued reward records, claim service, listener.
- Modify `ServerBankRepository`: add vote, ballot, execution, reward, and boost persistence.
- Modify `ServerBankService`: add cost deduction helper and vote-facing ledger operations.
- Modify `ServerBankCommand`: add `/serverbank claim`.
- Modify `VaultCommand`: add `/vault admin serverbank vote ...`.
- Modify `ServerBankDialog`: show active vote controls and route vote actions.
- Modify `BankLoginListener` or add `ServerBankRewardLoginListener`: auto-claim queued rewards on login.
- Modify `ServerBankBackupSystem`: export votes, ballots, executions, queued rewards, and boosts.
- Modify tests under `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/...`.

---

### Task 1: Config Model And Example Events

**Files:**
- Modify: `havenvault-plugin/src/main/resources/config.yml`
- Modify: `havenvault-plugin/src/main/resources/messages.yml`
- Modify: `havenvault-plugin/src/main/resources/gui.yml`
- Modify: `havenvault-plugin/src/main/resources/plugin.yml`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/event/ServerBankEventConfig.java`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/event/ServerBankEventDefinition.java`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/event/ServerBankEventCost.java`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/event/ServerBankEventAction.java`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/vote/ServerBankVotingSettings.java`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/reward/ServerBankRewardSettings.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/serverbank/event/ServerBankEventConfigTest.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/serverbank/vote/ServerBankVotingSettingsTest.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/PluginDescriptorTest.java`

- [ ] **Step 1: Write failing config tests**

Test that defaults parse four enabled example events: `community-payout`, `item-giveaway`, `interest-party`, and `command-celebration`. Assert fixed/range costs, action counts, and default reward expiration of seven days.

- [ ] **Step 2: Verify RED**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.serverbank.event.ServerBankEventConfigTest --tests dev.invisiblespiders.havenvault.plugin.serverbank.vote.ServerBankVotingSettingsTest
```

Expected: compile failure because the config model classes do not exist.

- [ ] **Step 3: Implement config records**

Implement immutable records for voting settings, reward settings, event definitions, event costs, and action definitions. Parsing rules:

- disabled events are skipped
- unknown action types invalidate only that event
- fixed costs require positive `amount`
- range costs require positive `min`, positive `max`, and `min <= max`
- durations accept suffixes `s`, `m`, `h`, and `d`
- default voting duration is five minutes
- default reward expiration is seven days

- [ ] **Step 4: Add defaults**

Add the example event YAML from the design spec to `config.yml`. Add the new GUI/message defaults and permission nodes:

```text
havenvault.serverbank.exempt.voting
havenvault.serverbank.exempt.rewards
```

- [ ] **Step 5: Verify GREEN and commit**

Run the focused tests and:

```powershell
git add havenvault-plugin/src/main/resources/config.yml havenvault-plugin/src/main/resources/messages.yml havenvault-plugin/src/main/resources/gui.yml havenvault-plugin/src/main/resources/plugin.yml havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/event havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/vote havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/serverbank/reward havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/serverbank/event havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/serverbank/vote havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/PluginDescriptorTest.java
git commit -m "Add server bank event configuration"
```

### Task 2: Voting Persistence

**Files:**
- Create: `havenvault-plugin/src/main/resources/db/havenvault/V7__server_bank_voting.sql`
- Modify: `havenvault-plugin/src/main/resources/db/havenvault/migrations.index`
- Create records in `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/serverbank`: `ServerBankVoteRecord`, `ServerBankBallotRecord`, `ServerBankVoteResultRecord`, `ServerBankEventExecutionRecord`, `ServerBankQueuedRewardRecord`, `ServerBankInterestBoostRecord`.
- Modify: `ServerBankRepository`
- Test: `ServerBankRepositoryTest`

- [ ] **Step 1: Write failing repository tests**

Cover creating a vote, finding active vote, recording ballots idempotently by vote/player, resolving a vote, inserting execution rows, inserting queued rewards, claiming rewards once, expiring rewards, and storing active interest boosts.

- [ ] **Step 2: Verify RED**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRepositoryTest
```

Expected: compile failure for missing repository methods/records.

- [ ] **Step 3: Add V7 migration**

Create tables:

- `havenvault_server_bank_votes`
- `havenvault_server_bank_ballots`
- `havenvault_server_bank_vote_results`
- `havenvault_server_bank_event_executions`
- `havenvault_server_bank_reward_queue`
- `havenvault_server_bank_interest_boosts`

Add uniqueness constraints for one active vote and one ballot per vote/player.

- [ ] **Step 4: Implement repository methods**

Add transactional methods for active vote creation/resolution, ballot upsert/reject, event execution records, reward claim state changes, and boost reads.

- [ ] **Step 5: Verify GREEN and commit**

Run repository tests and commit:

```powershell
git commit -m "Add server bank voting persistence"
```

### Task 3: Vote Service And Resolver

**Files:**
- Create: `ServerBankVoteService`
- Create: `ServerBankVoteResolver`
- Create: `ServerBankVoteChoice`
- Create: `ServerBankVoteOutcome`
- Create: `ServerBankVoteSnapshot`
- Modify: `ServerBankService` for event/reroll ledger deductions
- Test: `ServerBankVoteServiceTest`
- Test: `ServerBankVoteResolverTest`

- [ ] **Step 1: Write failing service tests**

Simulate three UUIDs. Cover one vote per player, voting-exempt players rejected, minimum vote failure, pass threshold, insufficient funds, reroll majority, replacement vote creation, and rerolled votes excluding reroll.

- [ ] **Step 2: Verify RED**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.serverbank.vote.ServerBankVoteServiceTest --tests dev.invisiblespiders.havenvault.plugin.serverbank.vote.ServerBankVoteResolverTest
```

- [ ] **Step 3: Implement service and resolver**

Keep vote counting pure in `ServerBankVoteResolver`. Keep Bukkit/player permission checks in service adapters. Deduct event/reroll costs through server-bank ledger methods only after resolver returns a passing or reroll-winning outcome.

- [ ] **Step 4: Verify GREEN and commit**

Run focused service tests and commit:

```powershell
git commit -m "Add server bank vote resolver"
```

### Task 4: Event Action Engine

**Files:**
- Create: `ServerBankEventExecutor`
- Create: `ServerBankActionPlan`
- Create: `ServerBankActionTarget`
- Create: `ServerBankCommandAction`
- Create: `ServerBankPayAction`
- Create: `ServerBankItemAction`
- Create: `ServerBankBroadcastAction`
- Create: `ServerBankInterestBoostAction`
- Test: `ServerBankEventExecutorTest`

- [ ] **Step 1: Write failing action tests**

Cover action planning for all five action types, online eligible target filtering, reward-exempt filtering, command rendering with `{player}`, and console commands marked non-queueable.

- [ ] **Step 2: Verify RED**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.serverbank.event.ServerBankEventExecutorTest
```

- [ ] **Step 3: Implement action execution**

Broadcast through Bukkit server audiences, pay through `HavenEconomyService`, give items through Bukkit inventories, dispatch commands as console, and record interest boosts in repository. Queue only pay/item rewards when configured and when the target voter is offline.

- [ ] **Step 4: Verify GREEN and commit**

Run focused action tests and commit:

```powershell
git commit -m "Add server bank event actions"
```

### Task 5: Reward Claiming

**Files:**
- Create: `ServerBankRewardService`
- Create: `ServerBankRewardLoginListener`
- Modify: `ServerBankCommand`
- Modify: `HavenVaultPlugin`
- Test: `ServerBankRewardServiceTest`
- Test: `ServerBankCommandTest`

- [ ] **Step 1: Write failing reward tests**

Cover queued pay rewards, queued item rewards, expired rewards, duplicate claim prevention, auto-claim on login, and `/serverbank claim` output for empty/success/failure.

- [ ] **Step 2: Verify RED**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.serverbank.reward.ServerBankRewardServiceTest --tests dev.invisiblespiders.havenvault.plugin.command.ServerBankCommandTest
```

- [ ] **Step 3: Implement claim service and command**

Claims should mark rewards claimed only after delivery succeeds. Expired rewards are marked expired before delivery attempts. Item rewards fail cleanly if inventory space is not available.

- [ ] **Step 4: Verify GREEN and commit**

Run focused tests and commit:

```powershell
git commit -m "Add server bank reward claiming"
```

### Task 6: Commands, Scheduler, And Dialogs

**Files:**
- Modify: `VaultCommand`
- Modify: `ServerBankDialog`
- Create: `ServerBankVoteDialog`
- Modify: `HavenVaultPlugin`
- Test: `VaultCommandTest`
- Test: `ServerBankDialogTest`

- [ ] **Step 1: Write failing command/dialog tests**

Cover admin command parsing for `vote create`, `vote random`, `vote cancel`, `vote resolve`, `vote status`, and `votes`. Cover dialog active-vote placeholders and Yes/No/Reroll button availability.

- [ ] **Step 2: Verify RED**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.command.VaultCommandTest --tests dev.invisiblespiders.havenvault.plugin.dialog.ServerBankDialogTest
```

- [ ] **Step 3: Implement command and dialog wiring**

Wire admin commands to `ServerBankVoteService`. Show active vote controls in `ServerBankDialog`. Use scheduler ticks to resolve expired votes; keep `/vault admin serverbank vote resolve` for admin testing and recovery.

- [ ] **Step 4: Verify GREEN and commit**

Run focused command/dialog tests and commit:

```powershell
git commit -m "Wire server bank vote commands and dialogs"
```

### Task 7: Backups And Full Verification

**Files:**
- Modify: `ServerBankBackupSystem`
- Test: `ServerBankBackupSystemTest`
- Test: `PluginDescriptorTest`

- [ ] **Step 1: Write failing backup tests**

Assert server-bank backups include vote rows, ballots, result history, executions, queued rewards, and interest boosts.

- [ ] **Step 2: Implement backup export**

Extend the existing server-bank backup payload without changing the current transaction/balance fields.

- [ ] **Step 3: Full verification**

Run:

```powershell
.\gradlew.bat -PuseMavenLocal=true test build
git diff --check
```

- [ ] **Step 4: Push and open draft PR**

Push:

```powershell
git push -u origin codex/serverbank-phase-4
```

Open the PR as draft if PR 41 is not yet merged. Note that it is stacked on PR 41 because it expects the separate Server Bank History dialog cleanup.

---

## Self-Review

- Spec coverage: voting, events, example events, reroll, rewards, interest boosts, UI, admin commands, safety, permissions, and backups are mapped to tasks.
- Placeholder scan: no unfinished placeholder markers are present.
- Type consistency: package and class names stay under the existing `serverbank`, `dialog`, `command`, `persistence`, and `backup` conventions.
- Scope: MobRarity and external plugin hooks remain out of Phase 4 and are reserved for a later PR.
