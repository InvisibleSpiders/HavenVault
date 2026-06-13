package dev.invisiblespiders.havenvault.plugin.menu;

import static org.assertj.core.api.Assertions.assertThat;

import dev.invisiblespiders.havenvault.plugin.text.TextFormatter;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class StorageMenuTest {

    @Test
    void pageIconsUseConfiguredMaterials() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("gui.storage.page-icon.material", "DIAMOND");
        config.set("gui.storage.current-page-icon.material", "EMERALD");
        GuiSettings.StorageGui gui = GuiSettings.from(config, new TextFormatter()).storage;

        assertThat(StorageMenu.pageIconMaterial(false, gui)).isEqualTo(Material.DIAMOND);
        assertThat(StorageMenu.pageIconMaterial(true, gui)).isEqualTo(Material.EMERALD);
    }

    @Test
    void friendlyNameTitleCasesEachMaterialWord() {
        assertThat(StorageMenu.friendlyMaterialName(Material.OAK_WOOD)).isEqualTo("Oak Wood");
    }

    @Test
    void pageListConfigReadsModeLimitAndFormats() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("gui.storage.page-list.mode", "fullest-slots");
        config.set("gui.storage.page-list.limit", 2);
        config.set("gui.storage.page-list.line-format", "&7#{slot_index} {item_name} x{quantity}");
        config.set("gui.storage.page-list.separator", "&8---");
        config.set("gui.storage.page-list.overflow-format", "&8+{remaining}");

        GuiSettings.StorageGui gui = GuiSettings.from(config, new TextFormatter()).storage;

        assertThat(gui.pageList.mode()).isEqualTo(GuiSettings.PageListMode.FULLEST_SLOTS);
        assertThat(gui.pageList.limit()).isEqualTo(2);
        assertThat(gui.pageList.lineFormat()).isEqualTo("&7#{slot_index} {item_name} x{quantity}");
        assertThat(gui.pageList.separator()).isEqualTo("&8---");
        assertThat(gui.pageList.overflowFormat()).isEqualTo("&8+{remaining}");
    }

    @Test
    void pageListCanShowFullestSlots() {
        GuiSettings.PageListConfig pageList = new GuiSettings.PageListConfig(
            GuiSettings.PageListMode.FULLEST_SLOTS,
            2,
            "&7{item_name}:{quantity}:{slot_index}",
            "&8---",
            "&8+{remaining}",
            new TextFormatter()
        );
        List<StorageMenu.PageListEntry> entries = List.of(
            new StorageMenu.PageListEntry(0, "stone", "Stone", 10),
            new StorageMenu.PageListEntry(1, "dirt", "Dirt", 90),
            new StorageMenu.PageListEntry(2, "oak", "Oak Log", 40)
        );

        StorageMenu.PageListRender render = StorageMenu.renderPageList(null, entries, pageList);

        assertThat(render.lines()).containsExactly(
            "\u00a77Dirt:90:1",
            "\u00a77Oak Log:40:2"
        );
        assertThat(render.remaining()).isEqualTo(1);
    }

    @Test
    void pageListCanAggregateMostStoredItems() {
        GuiSettings.PageListConfig pageList = new GuiSettings.PageListConfig(
            GuiSettings.PageListMode.MOST_STORED_ITEMS,
            2,
            "&7{item_name}:{quantity}",
            "&8---",
            "&8+{remaining}",
            new TextFormatter()
        );
        List<StorageMenu.PageListEntry> entries = List.of(
            new StorageMenu.PageListEntry(0, "stone", "Stone", 10),
            new StorageMenu.PageListEntry(1, "dirt", "Dirt", 50),
            new StorageMenu.PageListEntry(2, "stone", "Stone", 80)
        );

        StorageMenu.PageListRender render = StorageMenu.renderPageList(null, entries, pageList);

        assertThat(render.lines()).containsExactly(
            "\u00a77Stone:90",
            "\u00a77Dirt:50"
        );
        assertThat(render.remaining()).isEqualTo(0);
    }
}
