package dev.invisiblespiders.havenvault.plugin.claim;

import static org.junit.jupiter.api.Assertions.*;

import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ClaimUpgradeConfigTest {

    private static YamlConfiguration yaml(String content) throws InvalidConfigurationException {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(content);
        return config;
    }

    @Test
    void parsesFullSection() throws Exception {
        YamlConfiguration config = yaml("""
            claim-upgrades:
              enabled: true
              base-cost: 250.0
              cost-multiplier: 1.2
              default-limit: 8
              currency: xp
              item-currency:
                material: EMERALD
                amount: 3
              bulk-options:
                - chunks: 1
                - chunks: 5
                  discount: 0.10
            """);

        ClaimUpgradeConfig cfg = ClaimUpgradeConfig.from(config);

        assertTrue(cfg.enabled());
        assertEquals(250.0, cfg.baseCost(), 0.001);
        assertEquals(1.2, cfg.costMultiplier(), 0.001);
        assertEquals(8, cfg.defaultLimit());
        assertEquals("xp", cfg.currency());
        assertEquals(Material.EMERALD, cfg.itemMaterial());
        assertEquals(3, cfg.itemAmount());
        assertEquals(2, cfg.bulkOptions().size());
        assertEquals(1, cfg.bulkOptions().get(0).chunks());
        assertEquals(0.0, cfg.bulkOptions().get(0).discount(), 0.001);
        assertEquals(5, cfg.bulkOptions().get(1).chunks());
        assertEquals(0.10, cfg.bulkOptions().get(1).discount(), 0.001);
    }

    @Test
    void returnsDisabledWhenSectionAbsent() throws Exception {
        assertFalse(ClaimUpgradeConfig.from(new YamlConfiguration()).enabled());
    }

    @Test
    void returnsDisabledWhenEnabledFalse() throws Exception {
        assertFalse(ClaimUpgradeConfig.from(yaml("claim-upgrades:\n  enabled: false")).enabled());
    }

    @Test
    void appliesDefaultsForMissingKeys() throws Exception {
        ClaimUpgradeConfig cfg = ClaimUpgradeConfig.from(yaml("claim-upgrades:\n  enabled: true"));
        assertEquals(500.0, cfg.baseCost(), 0.001);
        assertEquals(1.1, cfg.costMultiplier(), 0.001);
        assertEquals(10, cfg.defaultLimit());
        assertEquals("money", cfg.currency());
        assertEquals(Material.DIAMOND, cfg.itemMaterial());
        assertEquals(1, cfg.itemAmount());
        assertTrue(cfg.bulkOptions().isEmpty());
    }
}
