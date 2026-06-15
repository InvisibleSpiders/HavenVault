package dev.invisiblespiders.havenvault.plugin.upgrade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.invisiblespiders.haven.api.upgrade.UpgradeDefinition;
import dev.invisiblespiders.haven.api.upgrade.UpgradeEffect;
import dev.invisiblespiders.haven.api.upgrade.UpgradeScope;
import dev.invisiblespiders.haven.api.upgrade.UpgradeVisibility;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class HavenVaultUpgradeConfigTest {

    @Test
    void parsesBundledHavenVaultUpgradeTracks() {
        HavenVaultUpgradeConfig config = HavenVaultUpgradeConfig.from(resource("upgrades.yml"));

        assertThat(config.categories())
            .extracting(category -> category.id() + ":" + category.icon() + ":" + category.sortOrder())
            .containsExactly("bank:GOLD_INGOT:10", "storage:CHEST:20", "armory:IRON_CHESTPLATE:30");

        assertThat(config.definitions())
            .extracting(UpgradeDefinition::id)
            .containsExactly("havenvault:bank-cap", "havenvault:storage-slots", "havenvault:armory-slots");

        UpgradeDefinition bankCap = config.definitions().get(0);
        assertThat(bankCap.providerId()).isEqualTo("havenvault");
        assertThat(bankCap.category().id()).isEqualTo("bank");
        assertThat(bankCap.scope()).isEqualTo(UpgradeScope.PLAYER);
        assertThat(bankCap.visibility()).isEqualTo(UpgradeVisibility.VISIBLE);
        assertThat(bankCap.levels().getFirst().requirements().getFirst().type()).isEqualTo("money");
        assertThat(bankCap.levels().getFirst().effects()).extracting(UpgradeEffect::type)
            .containsExactly("bank-cap");

        UpgradeDefinition storageSlots = config.definitions().get(1);
        assertThat(storageSlots.category().id()).isEqualTo("storage");
        assertThat(storageSlots.levels().getFirst().effects()).extracting(UpgradeEffect::type)
            .containsExactly("storage-slots");

        UpgradeDefinition armorySlots = config.definitions().get(2);
        assertThat(config.defaultArmorySlots()).isEqualTo(1);
        assertThat(config.maxArmorySlots()).isEqualTo(9);
        assertThat(armorySlots.category().id()).isEqualTo("armory");
        assertThat(armorySlots.levels()).hasSize(config.maxArmorySlots() - config.defaultArmorySlots());
        assertThat(armorySlots.levels().getFirst().level()).isEqualTo(1);
        assertThat(armorySlots.levels().getFirst().effects()).extracting(UpgradeEffect::type)
            .containsExactly("armory-slots");
    }

    @Test
    void acceptsBareAndHavenVaultNamespacedIds() {
        HavenVaultUpgradeConfig config = HavenVaultUpgradeConfig.from(yaml("""
            categories:
              bank:
                name: "Bank"
            upgrades:
              havenvault:bank-cap:
                category: "bank"
                levels:
                  1:
                    name: "Bank Cap I"
                    effects:
                      - type: "bank-cap"
                        amount: "1000"
              storage-slots:
                category: "bank"
                levels:
                  1:
                    name: "Storage I"
                    effects:
                      - type: "storage-slots"
                        count: "1"
            """));

        assertThat(config.definitions()).extracting(UpgradeDefinition::id)
            .containsExactly("havenvault:bank-cap", "havenvault:storage-slots");
    }

    @Test
    void rejectsForeignNamespaceAndInvalidSyntax() {
        assertThatThrownBy(() -> HavenVaultUpgradeConfig.from(yaml("""
            categories:
              bank:
                name: "Bank"
            upgrades:
              landclaims:claim-limit:
                category: "bank"
                levels:
                  1:
                    name: "Claim Limit"
                    effects:
                      - type: "bank-cap"
                        amount: "1000"
            """)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("landclaims:claim-limit");

        assertThatThrownBy(() -> HavenVaultUpgradeConfig.from(yaml("""
            upgrades:
              "bank cap!":
                levels:
                  1:
                    name: "Bank Cap"
                    effects:
                      - type: "bank-cap"
                        amount: "1000"
            """)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("bank cap!");
    }

    private static YamlConfiguration resource(String name) {
        InputStream stream = HavenVaultUpgradeConfigTest.class.getClassLoader().getResourceAsStream(name);
        assertThat(stream).as(name).isNotNull();
        return YamlConfiguration.loadConfiguration(new InputStreamReader(stream, StandardCharsets.UTF_8));
    }

    private static YamlConfiguration yaml(String contents) {
        YamlConfiguration configuration = new YamlConfiguration();
        try {
            configuration.loadFromString(contents);
        } catch (Exception exception) {
            throw new IllegalArgumentException(exception);
        }
        return configuration;
    }
}
