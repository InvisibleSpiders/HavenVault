# HavenVault Foundation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the HavenVault repository foundation, public API contracts, and persistence/migration foundation for the first real code PRs.

**Architecture:** HavenVault is a standalone multi-module Gradle project with `havenvault-api` for stable service contracts and `havenvault-plugin` for Paper runtime code. The plugin depends on HavenCore at runtime, resolves HavenCore services via `HavenAPI`, registers HavenVault services with Bukkit `ServicesManager`, and stores data through HavenCore's shared datasource.

**Tech Stack:** Java 25, Gradle Kotlin DSL, Paper 26.1.2, JUnit 5, AssertJ, Mockito, SQLite JDBC for repository tests, HavenCore API 1.0.0, Bukkit ServicesManager.

---

## File Structure

Create or modify these files:

- `settings.gradle.kts`: Gradle plugin/repository management and module includes.
- `build.gradle.kts`: shared Java 25 and test configuration for subprojects.
- `havenvault-api/build.gradle.kts`: API module dependencies.
- `havenvault-plugin/build.gradle.kts`: Paper plugin module dependencies, Shadow jar, resources expansion.
- `havenvault-plugin/src/main/resources/plugin.yml`: Paper/Bukkit plugin descriptor with commands, permissions, and HavenCore dependency.
- `havenvault-plugin/src/main/resources/config.yml`: baseline config for storage, bank, armory, backups, and timezone.
- `havenvault-plugin/src/main/resources/messages.yml`: baseline player/admin messages.
- `havenvault-plugin/src/main/resources/db/havenvault/V1__foundation.sql`: initial migration for service health and metadata.
- `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/model/*.java`: immutable API model/result records and enums.
- `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/service/*.java`: public service contracts.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/HavenVaultPlugin.java`: plugin bootstrap and service registration.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/*.java`: first no-op/read-only service implementations.
- `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/*.java`: migration registration and repository test utilities.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/*.java`: plugin descriptor/config tests.
- `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/*.java`: migration/repository foundation tests.
- `.github/workflows/build.yml`: CI build for all modules.
- `README.md`: updated project build/runtime overview.

---

### Task 1: Gradle Multi-Module Foundation

**Files:**
- Modify: `settings.gradle.kts`
- Modify: `build.gradle.kts`
- Create: `havenvault-api/build.gradle.kts`
- Create: `havenvault-plugin/build.gradle.kts`

- [ ] **Step 1: Write the failing structure test**

Create `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/ProjectStructureTest.java`:

```java
package dev.invisiblespiders.havenvault.plugin;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class ProjectStructureTest {

    @Test
    void expectedModulesExist() {
        assertThat(Files.exists(Path.of("..", "havenvault-api", "build.gradle.kts"))).isTrue();
        assertThat(Files.exists(Path.of("build.gradle.kts"))).isTrue();
    }
}
```

- [ ] **Step 2: Run the test and verify it fails**

Run:

```powershell
.\gradlew.bat -p . --no-daemon :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.ProjectStructureTest
```

Expected: Gradle fails because the wrapper/modules are not configured yet.

- [ ] **Step 3: Add Gradle settings**

Replace `settings.gradle.kts` with:

```kotlin
pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenLocal()
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://repo.codemc.io/repository/maven-public/")
        maven("https://maven.pkg.github.com/InvisibleSpiders/HavenCore") {
            credentials {
                username = providers.gradleProperty("gpr.user")
                    .orElse(providers.environmentVariable("GITHUB_ACTOR"))
                    .orElse("InvisibleSpiders")
                    .get()
                password = providers.gradleProperty("gpr.key")
                    .orElse(providers.environmentVariable("GITHUB_TOKEN"))
                    .orElse("")
                    .get()
            }
        }
    }
}

rootProject.name = "HavenVault"
include("havenvault-api", "havenvault-plugin")
```

- [ ] **Step 4: Add root build config**

Replace `build.gradle.kts` with:

```kotlin
plugins {
    java
}

subprojects {
    apply(plugin = "java")

    group = "dev.invisiblespiders.havenvault"
    version = "0.1.0-SNAPSHOT"

    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion.set(JavaLanguageVersion.of(25))
        withSourcesJar()
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(25)
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
    }
}
```

- [ ] **Step 5: Add module builds**

Create `havenvault-api/build.gradle.kts`:

```kotlin
plugins {
    `java-library`
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.1.2.build.69-stable")
}
```

Create `havenvault-plugin/build.gradle.kts`:

```kotlin
plugins {
    `java-library`
    id("com.gradleup.shadow") version "8.3.1"
}

dependencies {
    api(project(":havenvault-api"))

    compileOnly("io.papermc.paper:paper-api:26.1.2.build.69-stable")
    compileOnly("dev.invisiblespiders.haven:haven-api:1.0.0")

    testImplementation(project(":havenvault-api"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.12.2")
    testImplementation("org.assertj:assertj-core:3.27.3")
    testImplementation("org.mockito:mockito-core:5.18.0")
    testImplementation("io.papermc.paper:paper-api:26.1.2.build.69-stable")
    testImplementation("dev.invisiblespiders.haven:haven-api:1.0.0")
    testRuntimeOnly("org.xerial:sqlite-jdbc:3.49.1.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.processResources {
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
}

tasks.jar {
    enabled = false
}

tasks.shadowJar {
    archiveBaseName.set("HavenVault")
    archiveVersion.set(project.version.toString())
    archiveClassifier.set("")
}

tasks.build {
    dependsOn(tasks.shadowJar)
}
```

- [ ] **Step 6: Run Gradle tests**

Run:

```powershell
.\gradlew.bat -p . --no-daemon test
```

Expected: PASS after the wrapper exists. If the repository does not yet include Gradle wrapper files, copy `gradle/`, `gradlew`, and `gradlew.bat` from the sibling Haven workspace root before running.

- [ ] **Step 7: Commit**

```powershell
git add settings.gradle.kts build.gradle.kts havenvault-api/build.gradle.kts havenvault-plugin/build.gradle.kts havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/ProjectStructureTest.java
git commit -m "build: add HavenVault multi-module foundation"
```

---

### Task 2: Plugin Descriptor, Config, Messages, And CI

**Files:**
- Create: `havenvault-plugin/src/main/resources/plugin.yml`
- Create: `havenvault-plugin/src/main/resources/config.yml`
- Create: `havenvault-plugin/src/main/resources/messages.yml`
- Create: `.github/workflows/build.yml`
- Modify: `README.md`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/PluginDescriptorTest.java`

- [ ] **Step 1: Write plugin descriptor/config tests**

Create `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/PluginDescriptorTest.java`:

```java
package dev.invisiblespiders.havenvault.plugin;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PluginDescriptorTest {

    @Test
    void pluginDescriptorDeclaresCommandsPermissionsAndHavenCoreDependency() {
        YamlConfiguration plugin = YamlConfiguration.loadConfiguration(new File("src/main/resources/plugin.yml"));

        assertThat(plugin.getString("name")).isEqualTo("HavenVault");
        assertThat(plugin.getString("main")).isEqualTo("dev.invisiblespiders.havenvault.plugin.HavenVaultPlugin");
        assertThat(plugin.getStringList("depend")).containsExactly("HavenCore");
        assertThat(plugin.getConfigurationSection("commands.vault")).isNotNull();
        assertThat(plugin.getStringList("commands.vault.aliases")).contains("havenvault");
        assertThat(plugin.getConfigurationSection("commands.storage")).isNotNull();
        assertThat(plugin.getConfigurationSection("commands.bank")).isNotNull();
        assertThat(plugin.getConfigurationSection("commands.armory")).isNotNull();
        assertThat(plugin.getConfigurationSection("commands.deposit")).isNotNull();
        assertThat(plugin.getConfigurationSection("permissions.havenvault.admin.children")).isNotNull();
    }

    @Test
    void defaultConfigIncludesSafeStorageBankArmoryAndBackupSections() {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(new File("src/main/resources/config.yml"));

        assertThat(config.getStringList("storage.blacklist.materials")).contains("SHULKER_BOX", "BUNDLE");
        assertThat(config.getBoolean("bank.enabled")).isTrue();
        assertThat(config.getString("bank.timezone")).isEqualTo("system");
        assertThat(config.getInt("bank.missed-day-penalty-multiplier")).isEqualTo(2);
        assertThat(config.getBoolean("armory.enabled")).isTrue();
        assertThat(config.getBoolean("backups.enabled")).isTrue();
        assertThat(config.getStringList("backups.systems")).containsExactly("storage", "bank", "armory", "upgrades");
    }

    @Test
    void messagesIncludeInterestAndSafetyResponses() {
        YamlConfiguration messages = YamlConfiguration.loadConfiguration(new File("src/main/resources/messages.yml"));

        List<String> keys = messages.getConfigurationSection("messages").getKeys(true).stream().toList();
        assertThat(keys).contains(
            "interest-collected",
            "storage.blacklisted-item",
            "storage.slot-occupied",
            "armory.unsafe-swap",
            "backup.created"
        );
    }
}
```

- [ ] **Step 2: Run the descriptor tests and verify they fail**

Run:

```powershell
.\gradlew.bat -p . --no-daemon :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.PluginDescriptorTest
```

Expected: FAIL because resource files do not exist yet.

- [ ] **Step 3: Add `plugin.yml`**

Create `havenvault-plugin/src/main/resources/plugin.yml`:

```yaml
name: HavenVault
version: '${version}'
main: dev.invisiblespiders.havenvault.plugin.HavenVaultPlugin
api-version: '26.1'
author: Nick
description: Virtual item storage, personal banking, and armory sets for the Haven suite.
depend:
  - HavenCore
commands:
  vault:
    description: Opens the HavenVault hub or admin commands.
    usage: /vault
    aliases: [havenvault]
  storage:
    description: Opens virtual item storage.
    usage: /storage
    aliases: [store]
  bank:
    description: Opens the personal bank.
    usage: /bank
    aliases: [vbank]
  armory:
    description: Opens armory sets or equips a named set.
    usage: /armory
    aliases: [gear, sets]
  deposit:
    description: Quick-deposits inventory items into virtual storage.
    usage: /deposit [all]
permissions:
  havenvault.use:
    description: Allows opening the HavenVault hub.
    default: true
  havenvault.storage:
    description: Allows storage menu and quick deposit access.
    default: true
  havenvault.bank:
    description: Allows personal bank access.
    default: true
  havenvault.armory:
    description: Allows armory access.
    default: true
  havenvault.admin:
    description: Grants all HavenVault admin permissions.
    default: op
    children:
      havenvault.admin.storage: true
      havenvault.admin.bank: true
      havenvault.admin.armory: true
      havenvault.admin.backup: true
  havenvault.admin.storage:
    description: Allows storage slot administration.
    default: op
  havenvault.admin.bank:
    description: Allows bank administration.
    default: op
  havenvault.admin.armory:
    description: Allows armory slot administration.
    default: op
  havenvault.admin.backup:
    description: Allows manual backup commands.
    default: op
```

- [ ] **Step 4: Add `config.yml`**

Create `havenvault-plugin/src/main/resources/config.yml`:

```yaml
storage:
  enabled: true
  default-slot-capacity: 10000
  blacklist:
    materials:
      - SHULKER_BOX
      - WHITE_SHULKER_BOX
      - ORANGE_SHULKER_BOX
      - MAGENTA_SHULKER_BOX
      - LIGHT_BLUE_SHULKER_BOX
      - YELLOW_SHULKER_BOX
      - LIME_SHULKER_BOX
      - PINK_SHULKER_BOX
      - GRAY_SHULKER_BOX
      - LIGHT_GRAY_SHULKER_BOX
      - CYAN_SHULKER_BOX
      - PURPLE_SHULKER_BOX
      - BLUE_SHULKER_BOX
      - BROWN_SHULKER_BOX
      - GREEN_SHULKER_BOX
      - RED_SHULKER_BOX
      - BLACK_SHULKER_BOX
      - BUNDLE

bank:
  enabled: true
  timezone: system
  base-interest-rate: "0.001"
  daily-streak-rate-step: "0.0001"
  max-interest-rate: "0.01"
  missed-day-penalty-multiplier: 2
  max-offline-accrual-days: 7
  default-balance-cap: "100000.00"

armory:
  enabled: true

backups:
  enabled: true
  retain-days: 14
  systems:
    - storage
    - bank
    - armory
    - upgrades
```

- [ ] **Step 5: Add `messages.yml`**

Create `havenvault-plugin/src/main/resources/messages.yml`:

```yaml
messages:
  no-permission: "<red>You do not have permission to do that."
  interest-collected: "<green>Your bank earned <amount> interest at <rate>. Balance: <balance>."
  storage:
    blacklisted-item: "<red>That item cannot be stored."
    slot-occupied: "<red>That slot already stores a different item."
    slot-full: "<red>That storage slot is full."
    inventory-full: "<red>Your inventory does not have enough room."
  armory:
    invalid-item: "<red>Only armor and tools can be stored in armory sets."
    unsafe-swap: "<red>Cannot swap because one or more equipped items would have nowhere safe to go."
  backup:
    created: "<green>HavenVault backup created."
    failed: "<red>HavenVault backup failed. Check console."
```

- [ ] **Step 6: Add CI**

Create `.github/workflows/build.yml`:

```yaml
name: Build

on:
  pull_request:
  push:
    branches:
      - main

jobs:
  build:
    runs-on: ubuntu-latest
    permissions:
      contents: read
      packages: read
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '25'
      - uses: gradle/actions/setup-gradle@v4
      - name: Build
        env:
          GITHUB_TOKEN: ${{ secrets.GITHUB_TOKEN }}
        run: ./gradlew build
```

- [ ] **Step 7: Update README**

Replace `README.md` with:

```markdown
# HavenVault

HavenVault is a Paper plugin for the Haven suite. It provides virtual item storage, personal banking, and armory set management in one installable plugin jar.

## Runtime

- Paper 26.1+.
- Java 25.
- Required: HavenCore.

## Modules

- `havenvault-api`: public service contracts and models.
- `havenvault-plugin`: Paper plugin implementation.

## Build

```powershell
.\gradlew.bat build
```

The plugin jar is written to `havenvault-plugin/build/libs/HavenVault-0.1.0-SNAPSHOT.jar`.

## Design

See `docs/superpowers/specs/2026-06-10-havenvault-design.md`.
```

- [ ] **Step 8: Run tests**

Run:

```powershell
.\gradlew.bat -p . --no-daemon :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.PluginDescriptorTest
.\gradlew.bat -p . --no-daemon build
```

Expected: PASS.

- [ ] **Step 9: Commit**

```powershell
git add .github/workflows/build.yml README.md havenvault-plugin/src/main/resources/plugin.yml havenvault-plugin/src/main/resources/config.yml havenvault-plugin/src/main/resources/messages.yml havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/PluginDescriptorTest.java
git commit -m "chore: add plugin resources and CI"
```

---

### Task 3: Public API Contracts

**Files:**
- Create: `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/model/Capacity.java`
- Create: `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/model/VaultFailure.java`
- Create: `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/model/VaultResult.java`
- Create: `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/model/StorageSlotView.java`
- Create: `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/model/BankAccountView.java`
- Create: `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/model/ArmorySetView.java`
- Create: `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/service/HavenVaultStorageService.java`
- Create: `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/service/HavenVaultBankService.java`
- Create: `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/service/HavenVaultArmoryService.java`
- Test: `havenvault-api/src/test/java/dev/invisiblespiders/havenvault/api/model/VaultApiModelTest.java`

- [ ] **Step 1: Add API test dependencies**

Modify `havenvault-api/build.gradle.kts`:

```kotlin
plugins {
    `java-library`
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.1.2.build.69-stable")

    testImplementation("org.junit.jupiter:junit-jupiter:5.12.2")
    testImplementation("org.assertj:assertj-core:3.27.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
```

- [ ] **Step 2: Write API model tests**

Create `havenvault-api/src/test/java/dev/invisiblespiders/havenvault/api/model/VaultApiModelTest.java`:

```java
package dev.invisiblespiders.havenvault.api.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class VaultApiModelTest {

    @Test
    void capacityCanBeUnlimitedOrLimited() {
        assertThat(Capacity.unlimited().isUnlimited()).isTrue();
        assertThat(Capacity.limited(100).limit()).contains(100L);
    }

    @Test
    void vaultResultModelsSuccessAndFailureWithoutThrowing() {
        VaultResult<String> success = VaultResult.success("ok");
        VaultResult<String> failure = VaultResult.failure(VaultFailure.BLACKLISTED_ITEM, "Blocked item.");

        assertThat(success.succeeded()).isTrue();
        assertThat(success.value()).contains("ok");
        assertThat(failure.succeeded()).isFalse();
        assertThat(failure.failure()).contains(VaultFailure.BLACKLISTED_ITEM);
        assertThat(failure.message()).isEqualTo("Blocked item.");
    }

    @Test
    void bankAccountViewUsesBigDecimalAndServerDates() {
        UUID playerId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        BankAccountView view = new BankAccountView(
            playerId,
            new BigDecimal("100.00"),
            new BigDecimal("1000.00"),
            new BigDecimal("0.001"),
            3,
            LocalDate.of(2026, 6, 10)
        );

        assertThat(view.playerId()).isEqualTo(playerId);
        assertThat(view.balance()).isEqualByComparingTo("100.00");
        assertThat(view.lastAccrualDate()).isEqualTo(LocalDate.of(2026, 6, 10));
    }
}
```

- [ ] **Step 3: Run the API tests and verify they fail**

Run:

```powershell
.\gradlew.bat -p . --no-daemon :havenvault-api:test --tests dev.invisiblespiders.havenvault.api.model.VaultApiModelTest
```

Expected: FAIL because API models do not exist.

- [ ] **Step 4: Create API models**

Create `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/model/Capacity.java`:

```java
package dev.invisiblespiders.havenvault.api.model;

import java.util.OptionalLong;

public record Capacity(OptionalLong limit) {

    public static Capacity unlimited() {
        return new Capacity(OptionalLong.empty());
    }

    public static Capacity limited(long limit) {
        if (limit < 0) {
            throw new IllegalArgumentException("limit must be non-negative");
        }
        return new Capacity(OptionalLong.of(limit));
    }

    public boolean isUnlimited() {
        return limit.isEmpty();
    }
}
```

Create `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/model/VaultFailure.java`:

```java
package dev.invisiblespiders.havenvault.api.model;

public enum VaultFailure {
    PLAYER_NOT_FOUND,
    NO_SLOT,
    SLOT_OCCUPIED,
    SLOT_FULL,
    BLACKLISTED_ITEM,
    INSUFFICIENT_FUNDS,
    INVENTORY_FULL,
    ECONOMY_UNAVAILABLE,
    INVALID_ITEM,
    UNSAFE_SWAP,
    STORAGE_ERROR
}
```

Create `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/model/VaultResult.java`:

```java
package dev.invisiblespiders.havenvault.api.model;

import java.util.Optional;

public record VaultResult<T>(T value, VaultFailure failure, String message) {

    public static <T> VaultResult<T> success(T value) {
        return new VaultResult<>(value, null, "");
    }

    public static <T> VaultResult<T> failure(VaultFailure failure, String message) {
        return new VaultResult<>(null, failure, message == null ? "" : message);
    }

    public boolean succeeded() {
        return failure == null;
    }

    public Optional<T> value() {
        return Optional.ofNullable(value);
    }

    public Optional<VaultFailure> failure() {
        return Optional.ofNullable(failure);
    }
}
```

Create `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/model/StorageSlotView.java`:

```java
package dev.invisiblespiders.havenvault.api.model;

import java.util.Optional;
import java.util.UUID;

public record StorageSlotView(
    UUID playerId,
    int slotIndex,
    Optional<String> itemFingerprint,
    long quantity,
    Capacity capacity
) {}
```

Create `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/model/BankAccountView.java`:

```java
package dev.invisiblespiders.havenvault.api.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record BankAccountView(
    UUID playerId,
    BigDecimal balance,
    BigDecimal balanceCap,
    BigDecimal currentInterestRate,
    int streakDays,
    LocalDate lastAccrualDate
) {}
```

Create `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/model/ArmorySetView.java`:

```java
package dev.invisiblespiders.havenvault.api.model;

import java.util.UUID;

public record ArmorySetView(
    UUID playerId,
    int slotIndex,
    String name,
    boolean occupied
) {}
```

- [ ] **Step 5: Create API services**

Create `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/service/HavenVaultStorageService.java`:

```java
package dev.invisiblespiders.havenvault.api.service;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import dev.invisiblespiders.havenvault.api.model.StorageSlotView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;

import java.util.List;
import java.util.UUID;

public interface HavenVaultStorageService {

    List<StorageSlotView> slots(UUID playerId);

    VaultResult<Void> setSlotCount(UUID playerId, int slots);

    VaultResult<Void> addSlots(UUID playerId, int amount);

    VaultResult<Void> removeSlots(UUID playerId, int amount, boolean force);

    VaultResult<Void> setSlotCapacity(UUID playerId, int slotIndex, Capacity capacity);
}
```

Create `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/service/HavenVaultBankService.java`:

```java
package dev.invisiblespiders.havenvault.api.service;

import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;

import java.math.BigDecimal;
import java.util.UUID;

public interface HavenVaultBankService {

    BankAccountView account(UUID playerId);

    VaultResult<BankAccountView> deposit(UUID playerId, BigDecimal amount);

    VaultResult<BankAccountView> withdraw(UUID playerId, BigDecimal amount);

    VaultResult<BankAccountView> accrueForLogin(UUID playerId);
}
```

Create `havenvault-api/src/main/java/dev/invisiblespiders/havenvault/api/service/HavenVaultArmoryService.java`:

```java
package dev.invisiblespiders.havenvault.api.service;

import dev.invisiblespiders.havenvault.api.model.ArmorySetView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;

import java.util.List;
import java.util.UUID;

public interface HavenVaultArmoryService {

    List<ArmorySetView> sets(UUID playerId);

    VaultResult<Void> setSlotCount(UUID playerId, int slots);

    VaultResult<Void> addSlots(UUID playerId, int amount);

    VaultResult<Void> removeSlots(UUID playerId, int amount, boolean force);

    VaultResult<ArmorySetView> rename(UUID playerId, int slotIndex, String name);
}
```

- [ ] **Step 6: Run API tests**

Run:

```powershell
.\gradlew.bat -p . --no-daemon :havenvault-api:test
```

Expected: PASS.

- [ ] **Step 7: Commit**

```powershell
git add havenvault-api
git commit -m "feat: add HavenVault API contracts"
```

---

### Task 4: Plugin Bootstrap And Service Registration

**Files:**
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/HavenVaultPlugin.java`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/StorageServiceImpl.java`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/BankServiceImpl.java`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/ArmoryServiceImpl.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/ServiceDefaultsTest.java`

- [ ] **Step 1: Write default service tests**

Create `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/ServiceDefaultsTest.java`:

```java
package dev.invisiblespiders.havenvault.plugin.service;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ServiceDefaultsTest {

    private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Test
    void storageServiceStartsWithNoSlotsAndRejectsMutationUntilPersistenceIsWired() {
        StorageServiceImpl service = new StorageServiceImpl();

        assertThat(service.slots(PLAYER_ID)).isEmpty();
        assertThat(service.setSlotCapacity(PLAYER_ID, 0, Capacity.limited(100)).failure())
            .contains(VaultFailure.STORAGE_ERROR);
    }

    @Test
    void bankServiceReturnsDefaultAccountAndRejectsMovementUntilEconomyIsWired() {
        BankServiceImpl service = new BankServiceImpl();

        assertThat(service.account(PLAYER_ID).balance()).isEqualByComparingTo("0");
        assertThat(service.deposit(PLAYER_ID, BigDecimal.ONE).failure())
            .contains(VaultFailure.ECONOMY_UNAVAILABLE);
    }

    @Test
    void armoryServiceStartsWithNoSetsAndRejectsMutationUntilPersistenceIsWired() {
        ArmoryServiceImpl service = new ArmoryServiceImpl();

        assertThat(service.sets(PLAYER_ID)).isEmpty();
        assertThat(service.rename(PLAYER_ID, 0, "mining").failure())
            .contains(VaultFailure.STORAGE_ERROR);
    }
}
```

- [ ] **Step 2: Run service tests and verify they fail**

Run:

```powershell
.\gradlew.bat -p . --no-daemon :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.service.ServiceDefaultsTest
```

Expected: FAIL because implementations do not exist.

- [ ] **Step 3: Implement storage service stub**

Create `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/StorageServiceImpl.java`:

```java
package dev.invisiblespiders.havenvault.plugin.service;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import dev.invisiblespiders.havenvault.api.model.StorageSlotView;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;

import java.util.List;
import java.util.UUID;

public final class StorageServiceImpl implements HavenVaultStorageService {

    @Override
    public List<StorageSlotView> slots(UUID playerId) {
        return List.of();
    }

    @Override
    public VaultResult<Void> setSlotCount(UUID playerId, int slots) {
        return notReady();
    }

    @Override
    public VaultResult<Void> addSlots(UUID playerId, int amount) {
        return notReady();
    }

    @Override
    public VaultResult<Void> removeSlots(UUID playerId, int amount, boolean force) {
        return notReady();
    }

    @Override
    public VaultResult<Void> setSlotCapacity(UUID playerId, int slotIndex, Capacity capacity) {
        return notReady();
    }

    private VaultResult<Void> notReady() {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Storage persistence is not initialized.");
    }
}
```

- [ ] **Step 4: Implement bank service stub**

Create `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/BankServiceImpl.java`:

```java
package dev.invisiblespiders.havenvault.plugin.service;

import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public final class BankServiceImpl implements HavenVaultBankService {

    @Override
    public BankAccountView account(UUID playerId) {
        return new BankAccountView(
            playerId,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            0,
            LocalDate.of(1970, 1, 1)
        );
    }

    @Override
    public VaultResult<BankAccountView> deposit(UUID playerId, BigDecimal amount) {
        return economyUnavailable();
    }

    @Override
    public VaultResult<BankAccountView> withdraw(UUID playerId, BigDecimal amount) {
        return economyUnavailable();
    }

    @Override
    public VaultResult<BankAccountView> accrueForLogin(UUID playerId) {
        return VaultResult.success(account(playerId));
    }

    private VaultResult<BankAccountView> economyUnavailable() {
        return VaultResult.failure(VaultFailure.ECONOMY_UNAVAILABLE, "HavenCore economy is not initialized.");
    }
}
```

- [ ] **Step 5: Implement armory service stub**

Create `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/service/ArmoryServiceImpl.java`:

```java
package dev.invisiblespiders.havenvault.plugin.service;

import dev.invisiblespiders.havenvault.api.model.ArmorySetView;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;

import java.util.List;
import java.util.UUID;

public final class ArmoryServiceImpl implements HavenVaultArmoryService {

    @Override
    public List<ArmorySetView> sets(UUID playerId) {
        return List.of();
    }

    @Override
    public VaultResult<Void> setSlotCount(UUID playerId, int slots) {
        return notReady();
    }

    @Override
    public VaultResult<Void> addSlots(UUID playerId, int amount) {
        return notReady();
    }

    @Override
    public VaultResult<Void> removeSlots(UUID playerId, int amount, boolean force) {
        return notReady();
    }

    @Override
    public VaultResult<ArmorySetView> rename(UUID playerId, int slotIndex, String name) {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Armory persistence is not initialized.");
    }

    private VaultResult<Void> notReady() {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Armory persistence is not initialized.");
    }
}
```

- [ ] **Step 6: Implement plugin bootstrap**

Create `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/HavenVaultPlugin.java`:

```java
package dev.invisiblespiders.havenvault.plugin;

import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.service.ArmoryServiceImpl;
import dev.invisiblespiders.havenvault.plugin.service.BankServiceImpl;
import dev.invisiblespiders.havenvault.plugin.service.StorageServiceImpl;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public final class HavenVaultPlugin extends JavaPlugin {

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResource("messages.yml", false);

        StorageServiceImpl storage = new StorageServiceImpl();
        BankServiceImpl bank = new BankServiceImpl();
        ArmoryServiceImpl armory = new ArmoryServiceImpl();

        getServer().getServicesManager().register(HavenVaultStorageService.class, storage, this, ServicePriority.Normal);
        getServer().getServicesManager().register(HavenVaultBankService.class, bank, this, ServicePriority.Normal);
        getServer().getServicesManager().register(HavenVaultArmoryService.class, armory, this, ServicePriority.Normal);

        getLogger().info("HavenVault enabled.");
    }

    @Override
    public void onDisable() {
        getServer().getServicesManager().unregisterAll(this);
        getLogger().info("HavenVault disabled.");
    }
}
```

- [ ] **Step 7: Run tests**

Run:

```powershell
.\gradlew.bat -p . --no-daemon :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.service.ServiceDefaultsTest
.\gradlew.bat -p . --no-daemon build
```

Expected: PASS.

- [ ] **Step 8: Commit**

```powershell
git add havenvault-plugin/src/main/java havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/service/ServiceDefaultsTest.java
git commit -m "feat: register HavenVault API services"
```

---

### Task 5: Persistence Migration Foundation

**Files:**
- Create: `havenvault-plugin/src/main/resources/db/havenvault/V1__foundation.sql`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/HavenVaultMigrations.java`
- Create: `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/SchemaVersionRepository.java`
- Test: `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/SchemaVersionRepositoryTest.java`

- [ ] **Step 1: Write repository test**

Create `havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/SchemaVersionRepositoryTest.java`:

```java
package dev.invisiblespiders.havenvault.plugin.persistence;

import org.junit.jupiter.api.Test;
import org.sqlite.SQLiteDataSource;

import java.sql.Connection;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

class SchemaVersionRepositoryTest {

    @Test
    void readsFoundationMetadataAfterMigration() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite::memory:");

        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                CREATE TABLE havenvault_schema_metadata (
                    id INTEGER PRIMARY KEY CHECK (id = 1),
                    schema_version INTEGER NOT NULL,
                    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);
            statement.execute("INSERT INTO havenvault_schema_metadata (id, schema_version) VALUES (1, 1)");
        }

        SchemaVersionRepository repository = new SchemaVersionRepository(dataSource);

        assertThat(repository.currentVersion()).isEqualTo(1);
    }
}
```

- [ ] **Step 2: Run repository test and verify it fails**

Run:

```powershell
.\gradlew.bat -p . --no-daemon :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.persistence.SchemaVersionRepositoryTest
```

Expected: FAIL because `SchemaVersionRepository` does not exist.

- [ ] **Step 3: Add foundation migration**

Create `havenvault-plugin/src/main/resources/db/havenvault/V1__foundation.sql`:

```sql
CREATE TABLE IF NOT EXISTS havenvault_schema_metadata (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    schema_version INTEGER NOT NULL,
    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO havenvault_schema_metadata (id, schema_version)
VALUES (1, 1)
ON CONFLICT(id) DO UPDATE SET schema_version = excluded.schema_version;

CREATE TABLE IF NOT EXISTS havenvault_server_bank_state (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    reserved_global_interest_bonus TEXT NOT NULL DEFAULT '0',
    updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO havenvault_server_bank_state (id)
VALUES (1)
ON CONFLICT(id) DO NOTHING;
```

- [ ] **Step 4: Add migration registrar**

Create `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/HavenVaultMigrations.java`:

```java
package dev.invisiblespiders.havenvault.plugin.persistence;

import dev.invisiblespiders.haven.api.service.HavenDataSource;
import org.bukkit.plugin.Plugin;

import java.sql.SQLException;

public final class HavenVaultMigrations {

    public static final String PLUGIN_ID = "havenvault";
    public static final String LOCATION = "db/havenvault";

    private HavenVaultMigrations() {
    }

    public static void register(HavenDataSource dataSource, Plugin plugin) throws SQLException {
        dataSource.migrate(PLUGIN_ID, LOCATION, plugin.getClass().getClassLoader());
    }
}
```

- [ ] **Step 5: Add schema repository**

Create `havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence/SchemaVersionRepository.java`:

```java
package dev.invisiblespiders.havenvault.plugin.persistence;

import javax.sql.DataSource;
import java.sql.SQLException;

public final class SchemaVersionRepository {

    private final DataSource dataSource;

    public SchemaVersionRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public int currentVersion() throws SQLException {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement(
                 "SELECT schema_version FROM havenvault_schema_metadata WHERE id = 1"
             );
             var result = statement.executeQuery()) {
            if (!result.next()) {
                return 0;
            }
            return result.getInt("schema_version");
        }
    }
}
```

- [ ] **Step 6: Wire migration into plugin bootstrap**

Modify `HavenVaultPlugin.onEnable()` to resolve HavenCore datasource and run migrations before service registration:

```java
var havenDataSource = dev.invisiblespiders.haven.api.HavenAPI.get(
    dev.invisiblespiders.haven.api.service.HavenDataSource.class
);
HavenVaultMigrations.register(havenDataSource, this);
```

Catch `SQLException`, log a severe message, disable the plugin, and return before registering services:

```java
try {
    var havenDataSource = dev.invisiblespiders.haven.api.HavenAPI.get(
        dev.invisiblespiders.haven.api.service.HavenDataSource.class
    );
    HavenVaultMigrations.register(havenDataSource, this);
} catch (SQLException e) {
    getLogger().severe("Failed to migrate HavenVault database: " + e.getMessage());
    getServer().getPluginManager().disablePlugin(this);
    return;
}
```

Add imports:

```java
import dev.invisiblespiders.haven.api.HavenAPI;
import dev.invisiblespiders.haven.api.service.HavenDataSource;
import dev.invisiblespiders.havenvault.plugin.persistence.HavenVaultMigrations;
import java.sql.SQLException;
```

- [ ] **Step 7: Run tests**

Run:

```powershell
.\gradlew.bat -p . --no-daemon :havenvault-plugin:test --tests dev.invisiblespiders.havenvault.plugin.persistence.SchemaVersionRepositoryTest
.\gradlew.bat -p . --no-daemon build
```

Expected: PASS.

- [ ] **Step 8: Commit**

```powershell
git add havenvault-plugin/src/main/resources/db/havenvault/V1__foundation.sql havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/persistence havenvault-plugin/src/main/java/dev/invisiblespiders/havenvault/plugin/HavenVaultPlugin.java havenvault-plugin/src/test/java/dev/invisiblespiders/havenvault/plugin/persistence/SchemaVersionRepositoryTest.java
git commit -m "feat: add HavenVault migration foundation"
```

---

### Task 6: Final Verification And PR

**Files:**
- Modify: no source changes expected.

- [ ] **Step 1: Run full verification**

Run:

```powershell
.\gradlew.bat -p . --no-daemon clean build
git diff --check
git status --short --branch
```

Expected:

- Gradle build passes.
- `git diff --check` has no whitespace errors.
- Worktree is clean after commits.

- [ ] **Step 2: Push branch**

```powershell
git push -u origin codex/havenvault-foundation
```

- [ ] **Step 3: Open PR**

Open a PR against `main` if the design PR has been merged. If not, open a stacked PR against `codex/havenvault-design`.

Suggested title:

```text
Add HavenVault foundation modules and API contracts
```

Suggested body:

```markdown
## Summary
- add multi-module Gradle foundation for havenvault-api and havenvault-plugin
- define initial public storage, bank, and armory service contracts
- add plugin descriptor, default config/messages, CI, service registration, and migration foundation

## Stacked on
- #1 Add HavenVault design spec

## Tests
- .\gradlew.bat -p . --no-daemon clean build
```

- [ ] **Step 4: Check PR status**

Run:

```powershell
gh pr checks <pr-number> --repo InvisibleSpiders/HavenVault
gh pr view <pr-number> --repo InvisibleSpiders/HavenVault --json mergeStateStatus,statusCheckRollup,url
```

Expected: Checks pass and merge state is `CLEAN` or waiting only on review.

---

## Self-Review Notes

Spec coverage:

- Repo foundation is covered by Tasks 1 and 2.
- API contracts are covered by Task 3.
- Persistence foundation and HavenCore datasource migration registration are covered by Task 5.
- Player-facing storage, bank, armory, backups, and menus are intentionally deferred to later milestone plans.
- The new repository requirement is satisfied by working only inside `C:\Users\ncobu\OneDrive\Documents\Haven\HavenVault`.

Placeholder scan:

- This plan contains no placeholder markers or unscoped implementation instructions.
- Deferred gameplay is named explicitly as later milestones, not hidden inside vague tasks.

Type consistency:

- Service names match the design spec: `HavenVaultStorageService`, `HavenVaultBankService`, `HavenVaultArmoryService`.
- Shared result type is consistently `VaultResult<T>`.
- Failure enum is consistently `VaultFailure`.
