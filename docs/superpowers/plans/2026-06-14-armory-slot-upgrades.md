# Armory Slot Upgrades Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add purchasable armory slot upgrades with 1 default slot and a configurable maximum.

**Architecture:** Upgrade effects will receive an `UpgradeContext` carrying bank, storage, and armory services. Effects will return `VaultResult<Void>` so purchases and admin grants can stop cleanly when an effect fails.

**Tech Stack:** Java 21/25, Bukkit/Paper API, JUnit 5, Mockito, AssertJ, Bukkit `YamlConfiguration`.

---

### Task 1: Upgrade Effect Context And Results

**Files:**
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/bank/upgrade/UpgradeEffect.java`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/bank/upgrade/UpgradeContext.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/bank/upgrade/BankCapIncreaseEffect.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/bank/upgrade/StorageSlotsEffect.java`
- Modify tests that mock `UpgradeEffect`

- [ ] Write failing tests that expect effect application to return a `VaultResult`.
- [ ] Add `UpgradeContext` with bank, storage, and armory service accessors.
- [ ] Change `UpgradeEffect.apply(UUID, UpgradeContext)` to return `VaultResult<Void>`.
- [ ] Update bank and storage effects to return service results.
- [ ] Update mocks and verifications to use `UpgradeContext`.

### Task 2: Armory Slot Effect

**Files:**
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/bank/upgrade/ArmorySlotsEffect.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/bank/upgrade/UpgradeRegistry.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/bank/upgrade/ArmorySlotsEffectTest.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/bank/upgrade/UpgradeRegistryTest.java`

- [ ] Write failing tests for successful slot addition and max-slot rejection.
- [ ] Add `armory-slots` parsing with `count` and `max`.
- [ ] Implement `ArmorySlotsEffect` using current `armoryService.sets(playerId).size()`.
- [ ] Return a failed `VaultResult` if armory service is missing or max would be exceeded.

### Task 3: Purchase And Admin Grant Wiring

**Files:**
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/dialog/UpgradesDialog.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/command/UpgradesCommand.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/command/BankCommand.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/command/VaultCommand.java`
- Modify: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/HavenVaultPlugin.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/dialog/UpgradesDialogTest.java`

- [ ] Write failing purchase tests proving a failed effect does not consume requirements or record the upgrade.
- [ ] Thread `HavenVaultArmoryService` into upgrade purchase and admin grant paths.
- [ ] Apply effects with an `UpgradeContext`.
- [ ] Stop and message on the first failed effect.

### Task 4: Defaults And Config Coverage

**Files:**
- Modify: `havenvault-plugin/src/main/resources/config.yml`
- Modify: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/PluginDescriptorTest.java`

- [ ] Add `armory.default-slots: 1` and keep `armory.max-sets` as the configurable ceiling.
- [ ] Add at least one example armory slot upgrade with `type: armory-slots`.
- [ ] Add tests confirming config has the armory upgrade and max slot setting.

### Task 5: Verification And PR

- [ ] Run targeted tests for upgrade, armory effect, and config defaults.
- [ ] Run `./gradlew.bat -PuseMavenLocal=true test build`.
- [ ] Run `git diff --check`.
- [ ] Commit implementation, push `codex/armory-slot-upgrades`, and open a PR.
