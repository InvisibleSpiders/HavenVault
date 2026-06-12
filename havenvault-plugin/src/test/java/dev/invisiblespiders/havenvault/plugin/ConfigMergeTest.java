package dev.invisiblespiders.havenvault.plugin;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ConfigMergeTest {

    /** Simulates mergeDefaults: apply jar defaults onto user config, return new keys. */
    private static Set<String> applyDefaults(YamlConfiguration current, YamlConfiguration defaults) {
        Set<String> newKeys = new HashSet<>(defaults.getKeys(true));
        newKeys.removeAll(current.getKeys(true));
        current.setDefaults(defaults);
        current.options().copyDefaults(true);
        return newKeys;
    }

    @Test
    void existingUserValues_areNeverOverwritten() {
        YamlConfiguration current = new YamlConfiguration();
        current.set("bank.interest-rate", 2.5);
        current.set("bank.some-flag", false);

        YamlConfiguration defaults = new YamlConfiguration();
        defaults.set("bank.interest-rate", 1.0);  // different default
        defaults.set("bank.some-flag", true);       // different default

        applyDefaults(current, defaults);

        assertThat(current.getDouble("bank.interest-rate")).isEqualTo(2.5);
        assertThat(current.getBoolean("bank.some-flag")).isFalse();
    }

    @Test
    void newDefaultKeys_areAdded() {
        YamlConfiguration current = new YamlConfiguration();
        current.set("bank.interest-rate", 2.5);

        YamlConfiguration defaults = new YamlConfiguration();
        defaults.set("bank.interest-rate", 1.0);
        defaults.set("bank.new-feature-enabled", true);
        defaults.set("storage.new-option", "value");

        applyDefaults(current, defaults);

        assertThat(current.getBoolean("bank.new-feature-enabled")).isTrue();
        assertThat(current.getString("storage.new-option")).isEqualTo("value");
    }

    @Test
    void serverBankEnabledDefault_isAddedAndReportedAsNewKey() {
        YamlConfiguration current = new YamlConfiguration();
        current.set("bank.interest-rate", 2.5);

        YamlConfiguration defaults = new YamlConfiguration();
        defaults.set("bank.interest-rate", 1.0);
        defaults.set("server-bank.enabled", true);

        Set<String> newKeys = applyDefaults(current, defaults);

        assertThat(current.getBoolean("server-bank.enabled")).isTrue();
        assertThat(newKeys).containsExactlyInAnyOrder("server-bank", "server-bank.enabled");
    }

    @Test
    void userCustomKeys_notInDefaults_arePreserved() {
        YamlConfiguration current = new YamlConfiguration();
        current.set("bank.interest-rate", 2.5);
        current.set("custom.user-added-key", "my-value");

        YamlConfiguration defaults = new YamlConfiguration();
        defaults.set("bank.interest-rate", 1.0);

        applyDefaults(current, defaults);

        assertThat(current.getString("custom.user-added-key")).isEqualTo("my-value");
    }

    @Test
    void returnsNewKeys_whenDefaultsContainUnknownKeys() {
        YamlConfiguration current = new YamlConfiguration();
        current.set("existing", "value");

        YamlConfiguration defaults = new YamlConfiguration();
        defaults.set("existing", "default");
        defaults.set("new-key-a", 1);
        defaults.set("new-key-b", true);

        Set<String> newKeys = applyDefaults(current, defaults);

        assertThat(newKeys).containsExactlyInAnyOrder("new-key-a", "new-key-b");
    }

    @Test
    void returnsEmptySet_whenNoNewKeys() {
        YamlConfiguration current = new YamlConfiguration();
        current.set("bank.rate", 1.5);

        YamlConfiguration defaults = new YamlConfiguration();
        defaults.set("bank.rate", 1.0);

        Set<String> newKeys = applyDefaults(current, defaults);

        assertThat(newKeys).isEmpty();
    }
}
