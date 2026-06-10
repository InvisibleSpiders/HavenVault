package dev.invisiblespiders.havenvault.plugin;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class PluginDescriptorTest {
    private static final File RESOURCES = new File("src/main/resources");

    @Test
    void pluginDescriptorDeclaresCommandsDependenciesAndPermissions() {
        YamlConfiguration plugin = load("plugin.yml");

        assertThat(plugin.getString("name")).isEqualTo("HavenVault");
        assertThat(plugin.getString("main"))
            .isEqualTo("dev.invisiblespiders.havenvault.plugin.HavenVaultPlugin");
        assertThat(plugin.getStringList("depend")).containsExactly("HavenCore");

        assertCommand(plugin, "vault", "havenvault");
        assertCommand(plugin, "storage", "store");
        assertCommand(plugin, "bank", "vbank");
        assertCommand(plugin, "armory", "gear", "sets");
        assertCommand(plugin, "deposit");

        assertPermission(plugin, "havenvault.storage");
        assertPermission(plugin, "havenvault.bank");
        assertPermission(plugin, "havenvault.armory");
        assertPermission(plugin, "havenvault.backup");

        ConfigurationSection adminChildren =
            plugin.getConfigurationSection("permissions.havenvault.admin.children");
        assertThat(adminChildren).isNotNull();
        assertThat(adminChildren.getBoolean("havenvault.storage")).isTrue();
        assertThat(adminChildren.getBoolean("havenvault.bank")).isTrue();
        assertThat(adminChildren.getBoolean("havenvault.armory")).isTrue();
        assertThat(adminChildren.getBoolean("havenvault.backup")).isTrue();
    }

    @Test
    void configDefinesSafeBaselineStorageBankArmoryBackupAndDateBehavior() {
        YamlConfiguration config = load("config.yml");

        assertThat(config.getStringList("storage.blacklist.default"))
            .contains("SHULKER_BOX", "BUNDLE", "WHITE_SHULKER_BOX", "BLACK_SHULKER_BOX");
        assertThat(config.getBoolean("bank.enabled")).isTrue();
        assertThat(config.getString("bank.timezone")).isEqualTo("system");
        assertThat(config.getInt("bank.missed-day-penalty-multiplier")).isEqualTo(2);
        assertThat(config.getInt("bank.max-offline-accrual-days")).isEqualTo(7);
        assertThat(config.getString("bank.rates.daily-interest")).isNotBlank();
        assertThat(config.getString("bank.caps.max-balance")).isNotBlank();
        assertThat(config.getString("date.timezone")).isEqualTo("system");

        assertThat(config.getConfigurationSection("armory")).isNotNull();
        assertThat(config.getBoolean("backups.enabled")).isTrue();
        assertThat(config.getInt("backups.retain-days")).isPositive();
        assertThat(config.getStringList("backups.systems"))
            .contains("storage", "bank", "armory", "upgrades");
    }

    @Test
    void messagesCoverPlayerAndAdminResourceOutcomes() {
        YamlConfiguration messages = load("messages.yml");

        assertMessage(messages, "player.no-permission");
        assertMessage(messages, "bank.interest-collected");
        assertMessage(messages, "bank.login-collection");
        assertMessage(messages, "storage.blacklisted");
        assertMessage(messages, "storage.occupied");
        assertMessage(messages, "storage.full");
        assertMessage(messages, "storage.inventory-full");
        assertMessage(messages, "armory.invalid");
        assertMessage(messages, "armory.unsafe");
        assertMessage(messages, "admin.backup-created");
        assertMessage(messages, "admin.backup-failed");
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

    private static void assertPermission(YamlConfiguration plugin, String permission) {
        assertThat(plugin.getConfigurationSection("permissions." + permission)).isNotNull();
    }

    private static void assertMessage(YamlConfiguration messages, String key) {
        assertThat(messages.getString(key)).isNotBlank();
    }
}
