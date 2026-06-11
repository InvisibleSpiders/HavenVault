package dev.invisiblespiders.havenvault.plugin.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ItemBlacklistTest {

    private static final Logger SILENT = Logger.getLogger("test");

    private ItemBlacklist of(String yaml) {
        YamlConfiguration config = new YamlConfiguration();
        try {
            YamlConfiguration.class.getMethod("loadFromString", String.class).invoke(config, yaml);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return new ItemBlacklist(config, SILENT);
    }

    @Test
    void blocksBlacklistedMaterials() {
        ItemBlacklist bl = of("storage:\n  blacklist:\n    default:\n      - SHULKER_BOX\n      - BUNDLE\n");
        assertThat(bl.isBlacklisted(Material.SHULKER_BOX)).isTrue();
        assertThat(bl.isBlacklisted(Material.BUNDLE)).isTrue();
    }

    @Test
    void allowsNonBlacklistedMaterial() {
        ItemBlacklist bl = of("storage:\n  blacklist:\n    default:\n      - SHULKER_BOX\n");
        assertThat(bl.isBlacklisted(Material.DIAMOND)).isFalse();
        assertThat(bl.isBlacklisted(Material.IRON_SWORD)).isFalse();
    }

    @Test
    void emptyListAllowsAll() {
        ItemBlacklist bl = of("storage:\n  blacklist:\n    default: []\n");
        assertThat(bl.isBlacklisted(Material.SHULKER_BOX)).isFalse();
    }

    @Test
    void missingKeyAllowsAll() {
        ItemBlacklist bl = of("{}");
        assertThat(bl.isBlacklisted(Material.SHULKER_BOX)).isFalse();
    }

    @Test
    void unknownMaterialNameIsIgnored() {
        ItemBlacklist bl = of("storage:\n  blacklist:\n    default:\n      - NOT_A_REAL_MATERIAL\n      - DIAMOND\n");
        assertThat(bl.isBlacklisted(Material.DIAMOND)).isTrue();
    }

    @Test
    void coloredShulkerBoxVariantsAreEachBlocked() {
        String yaml = "storage:\n  blacklist:\n    default:\n"
            + "      - WHITE_SHULKER_BOX\n      - BLACK_SHULKER_BOX\n      - RED_SHULKER_BOX\n";
        ItemBlacklist bl = of(yaml);
        assertThat(bl.isBlacklisted(Material.WHITE_SHULKER_BOX)).isTrue();
        assertThat(bl.isBlacklisted(Material.BLACK_SHULKER_BOX)).isTrue();
        assertThat(bl.isBlacklisted(Material.RED_SHULKER_BOX)).isTrue();
        assertThat(bl.isBlacklisted(Material.DIAMOND)).isFalse();
    }
}
