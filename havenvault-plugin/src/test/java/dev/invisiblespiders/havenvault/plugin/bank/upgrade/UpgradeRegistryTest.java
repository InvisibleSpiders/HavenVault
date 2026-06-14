package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class UpgradeRegistryTest {

    @Test
    void parsesArmorySlotUpgradeEffectWithConfiguredMax() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("armory.max-sets", 5);
        config.set("upgrades.armory-slot-2.display-name", "Armory Slot II");
        config.set("upgrades.armory-slot-2.effects", java.util.List.of(
            java.util.Map.of("type", "armory-slots", "count", 1)
        ));

        UpgradeRegistry registry = UpgradeRegistry.from(config, Logger.getLogger("test"));

        UpgradeDefinition upgrade = registry.find("armory-slot-2");
        assertThat(upgrade).isNotNull();
        assertThat(upgrade.effects()).hasSize(1);
        assertThat(upgrade.effects().getFirst()).isInstanceOf(ArmorySlotsEffect.class);
    }
}
