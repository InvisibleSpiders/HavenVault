package dev.invisiblespiders.havenvault.plugin;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class PluginDescriptorTest {
    private static final File RESOURCES = new File("src/main/resources");
    private static final Path ROOT = Path.of("..").toAbsolutePath().normalize();

    @Test
    void pluginDescriptorDeclaresCommandsDependenciesAndPermissions() throws IOException {
        YamlConfiguration plugin = load("plugin.yml");
        String pluginDescriptor =
            Files.readString(ROOT.resolve("havenvault-plugin/src/main/resources/plugin.yml"));

        assertThat(plugin.getString("name")).isEqualTo("HavenVault");
        assertThat(plugin.getString("main"))
            .isEqualTo("dev.invisiblespiders.havenvault.plugin.HavenVaultPlugin");
        assertThat(plugin.getStringList("depend")).containsExactly("HavenCore");
        assertThat(plugin.getStringList("softdepend")).containsExactlyInAnyOrder("PlaceholderAPI", "HavenClaims");

        assertCommand(plugin, "hvault", "havenvault", "vault");
        assertCommandPermission(plugin, "hvault", "havenvault.use");
        assertCommand(plugin, "storage", "store");
        assertCommandPermission(plugin, "storage", "havenvault.storage");
        assertCommand(plugin, "bank", "vbank");
        assertCommandPermission(plugin, "bank", "havenvault.bank");
        assertCommand(plugin, "serverbank", "sbank");
        assertCommandPermission(plugin, "serverbank", "havenvault.serverbank");
        assertCommand(plugin, "armory", "gear", "sets");
        assertCommandPermission(plugin, "armory", "havenvault.armory");
        assertCommand(plugin, "deposit");
        assertCommandPermission(plugin, "deposit", "havenvault.storage");
        assertThat(plugin.getConfigurationSection("commands.upgrades")).isNull();

        assertPermission(pluginDescriptor, "havenvault.use");
        assertPermission(pluginDescriptor, "havenvault.storage");
        assertPermission(pluginDescriptor, "havenvault.bank");
        assertPermission(pluginDescriptor, "havenvault.serverbank");
        assertPermission(pluginDescriptor, "havenvault.serverbank.exempt.interest");
        assertPermission(pluginDescriptor, "havenvault.serverbank.exempt.voting");
        assertPermission(pluginDescriptor, "havenvault.serverbank.exempt.rewards");
        assertPermission(pluginDescriptor, "havenvault.armory");
        assertPermission(pluginDescriptor, "havenvault.admin.storage");
        assertPermission(pluginDescriptor, "havenvault.admin.bank");
        assertPermission(pluginDescriptor, "havenvault.admin.serverbank");
        assertPermission(pluginDescriptor, "havenvault.admin.armory");
        assertPermission(pluginDescriptor, "havenvault.admin.backup");

        assertThat(pluginDescriptor).contains(
            "      havenvault.admin.storage: true",
            "      havenvault.admin.bank: true",
            "      havenvault.admin.serverbank: true",
            "      havenvault.admin.armory: true",
            "      havenvault.admin.backup: true"
        );
    }

    @Test
    void readmeDocumentsCommandPermissionsAndAdminNodes() throws IOException {
        String readme = Files.readString(ROOT.resolve("README.md"));

        assertThat(readme).contains(
            "`/vault`",
            "`havenvault.use`",
            "`havenvault.storage`",
            "`havenvault.bank`",
            "`/serverbank`",
            "`havenvault.serverbank`",
            "`havenvault.armory`",
            "`havenvault.admin.storage`",
            "`havenvault.admin.bank`",
            "`havenvault.admin.serverbank`",
            "`havenvault.admin.armory`",
            "`havenvault.admin.backup`"
        );
        assertThat(readme).doesNotContain("`havenvault.backup`");
    }

    @Test
    void ciWorkflowRunsGradleBuildWithJavaTwentyFive() throws IOException {
        String workflow = Files.readString(ROOT.resolve(".github/workflows/build.yml"));

        assertThat(workflow).contains(
            "pull_request:",
            "branches:",
            "- main",
            "java-version: '25'",
            "repository: InvisibleSpiders/HavenCore",
            ":haven-api:publishToMavenLocal",
            "run: ./gradlew -PuseMavenLocal=true test build"
        );
    }

    @Test
    void configDefinesSafeBaselineStorageBankArmoryBackupAndDateBehavior() {
        YamlConfiguration config = load("config.yml");
        YamlConfiguration upgrades = load("upgrades.yml");

        assertThat(config.getStringList("storage.blacklist.default"))
            .contains("SHULKER_BOX", "BUNDLE", "WHITE_SHULKER_BOX", "BLACK_SHULKER_BOX");
        assertThat(config.getBoolean("bank.enabled")).isTrue();
        assertThat(config.getString("bank.timezone")).isEqualTo("system");
        assertThat(config.getInt("bank.missed-day-penalty-multiplier")).isEqualTo(2);
        assertThat(config.getInt("bank.max-offline-accrual-days")).isEqualTo(7);
        assertThat(config.getString("bank.rates.daily-interest")).isNotBlank();
        assertThat(config.getString("bank.caps.max-balance")).isNotBlank();
        assertThat(config.getBoolean("server-bank.enabled")).isTrue();
        assertThat(config.getConfigurationSection("server-bank.milestones")).isNotNull();
        assertThat(config.getInt("server-bank.history.public-contributions-limit")).isEqualTo(10);
        assertThat(config.getInt("server-bank.history.admin-deposits-limit")).isEqualTo(10);
        assertThat(config.getInt("server-bank.history.admin-transactions-limit")).isEqualTo(10);
        assertThat(config.getBoolean("server-bank.refunds.enabled")).isTrue();
        assertThat(config.getBoolean("server-bank.voting.enabled")).isTrue();
        assertThat(config.getString("server-bank.voting.duration")).isEqualTo("5m");
        assertThat(config.getConfigurationSection("server-bank.events.community-payout")).isNotNull();
        assertThat(config.getConfigurationSection("server-bank.events.item-giveaway")).isNotNull();
        assertThat(config.getConfigurationSection("server-bank.events.interest-party")).isNotNull();
        assertThat(config.getConfigurationSection("server-bank.events.command-celebration")).isNotNull();
        assertThat(config.getString("server-bank.rewards.expire-after")).isEqualTo("7d");
        assertThat(config.getString("date.timezone")).isEqualTo("system");

        assertThat(config.getConfigurationSection("armory")).isNotNull();
        assertThat(config.getInt("armory.default-slots")).isEqualTo(1);
        assertThat(config.getInt("armory.max-sets")).isGreaterThan(1);
        assertThat(config.getConfigurationSection("upgrades")).isNull();
        assertThat(upgrades.getMapList("upgrades.armory-slots.levels.1.effects"))
            .anySatisfy(effect -> assertThat(effect.get("type")).isEqualTo("armory-slots"));
        assertThat(upgrades.getString("categories.bank.icon")).isEqualTo("GOLD_INGOT");
        assertThat(upgrades.getString("categories.storage.icon")).isEqualTo("CHEST");
        assertThat(upgrades.getString("categories.armory.icon")).isEqualTo("IRON_CHESTPLATE");
        assertThat(config.getBoolean("backups.enabled")).isTrue();
        assertThat(config.getInt("backups.retain-days")).isPositive();
        assertThat(config.getStringList("backups.systems"))
            .contains("storage", "bank", "server-bank", "armory", "upgrades");
    }

    @Test
    void messagesCoverPlayerAndAdminResourceOutcomes() {
        YamlConfiguration messages = load("messages.yml");

        assertMessage(messages, "player.no-permission");
        assertMessage(messages, "bank.interest-collected");
        assertMessage(messages, "bank.login-collection");
        assertMessage(messages, "server-bank.deposit-success");
        assertMessage(messages, "server-bank.bank-transfer-success");
        assertMessage(messages, "server-bank.history-unavailable");
        assertMessage(messages, "server-bank.milestone-reached");
        assertMessage(messages, "server-bank.milestone-lost");
        assertMessage(messages, "storage.blacklisted");
        assertMessage(messages, "storage.occupied");
        assertMessage(messages, "storage.full");
        assertMessage(messages, "storage.inventory-full");
        assertMessage(messages, "armory.invalid");
        assertMessage(messages, "armory.unsafe");
        assertMessage(messages, "upgrades.unavailable");
        assertMessage(messages, "upgrades.apply-failed");
        assertMessage(messages, "upgrades.max-armory-slots");
        assertMessage(messages, "upgrades.claim-purchase-success");
        assertMessage(messages, "upgrades.claim-purchase-failed");
        assertMessage(messages, "admin.backup-created");
        assertMessage(messages, "admin.backup-failed");
        assertMessage(messages, "admin.bank.upgrade-moved");
        assertMessage(messages, "admin.bank.upgrade-already-owned");
        assertMessage(messages, "admin.claim.no-permission");
        assertMessage(messages, "admin.claim.unavailable");
        assertMessage(messages, "admin.claim.usage");
        assertMessage(messages, "admin.claim.amount-at-least-one");
        assertMessage(messages, "admin.claim.limit-set");
        assertMessage(messages, "admin.claim.limit-added");
        assertMessage(messages, "admin.claim.limit-removed");
        assertMessage(messages, "admin.server-bank.adjusted");
        assertMessage(messages, "admin.server-bank.history-empty");
        assertMessage(messages, "admin.server-bank.history-failed");
        assertMessage(messages, "admin.server-bank.deposit-row");
        assertMessage(messages, "admin.server-bank.transaction-row");
        assertMessage(messages, "admin.server-bank.refund-success");
    }

    @Test
    void generatedDefaultsUseConfiguredBankDisplayNames() {
        YamlConfiguration messages = load("messages.yml");
        YamlConfiguration gui = load("gui.yml");

        assertThat(messages.getString("bank.balance")).contains("Bank Balance");
        assertThat(messages.getString("server-bank.balance")).contains("Server Bank");
        assertThat(messages.getString("server-bank.invalid-amount")).contains("Server Bank");
        assertThat(messages.getString("server-bank.deposit-failed")).contains("Server Bank");
        assertThat(messages.getString("server-bank.history-unavailable")).contains("Server Bank");
        assertThat(messages.getString("server-bank.bank-transfer-success")).contains("Your Bank", "Server Bank");
        assertThat(gui.getString("gui.dialogs.server-bank.bank-balance-line")).contains("Your Bank");
        assertThat(gui.getString("gui.dialogs.server-bank.server-balance-line")).contains("Server Bank");
        assertThat(gui.getString("gui.dialogs.server-bank.max-milestone-line")).contains("Server Bank");
        assertThat(gui.getString("gui.dialogs.server-bank.source-toggle-label")).contains("Your Bank");
        assertThat(gui.getString("gui.dialogs.bank.upgrades-legend")).contains("can't afford");
        assertThat(gui.getString("gui.dialogs.server-bank.history-label")).isEqualTo("History");
        assertThat(gui.getString("gui.dialogs.server-bank.contributions-title")).isEqualTo("Server Bank History");
    }

    private static YamlConfiguration load(String resourceName) {
        File resource = new File(RESOURCES, resourceName);
        assertThat(resource).exists();
        return YamlConfiguration.loadConfiguration(resource);
    }

    private static void assertCommand(
        YamlConfiguration plugin,
        String command,
        String... aliases
    ) {
        assertThat(plugin.getConfigurationSection("commands." + command)).isNotNull();
        assertThat(plugin.getStringList("commands." + command + ".aliases"))
            .containsExactly(aliases);
    }

    private static void assertPermission(String pluginDescriptor, String permission) {
        assertThat(pluginDescriptor).contains("  " + permission + ":");
    }

    private static void assertCommandPermission(
        YamlConfiguration plugin,
        String command,
        String permission
    ) {
        assertThat(plugin.getString("commands." + command + ".permission")).isEqualTo(permission);
    }

    private static void assertMessage(YamlConfiguration messages, String key) {
        assertThat(messages.getString(key)).isNotBlank();
    }
}
