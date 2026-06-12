package dev.invisiblespiders.havenvault.plugin.menu;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import dev.invisiblespiders.havenvault.plugin.text.TextFormatter;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class GuiSettingsPlaceholderTest {

    @Test
    void storageTitleAndButtonTextSupportPlaceholderApi() {
        Player player = mock(Player.class);
        YamlConfiguration config = new YamlConfiguration();
        config.set("gui.storage.title", "&6%player_name%'s Storage {page}/{total_pages}");
        config.set("gui.storage.empty-slot.name", "&a%player_name% slot {slot_index}");
        TextFormatter formatter = new TextFormatter((viewer, text) ->
            text.replace("%player_name%", "Aster"));

        GuiSettings settings = GuiSettings.from(config, formatter);

        assertThat(settings.storage.title(player, 2, 5))
            .isEqualTo("§6Aster's Storage 2/5");
        assertThat(settings.storage.emptySlot.renderName(player, Map.of("slot_index", "7")))
            .isEqualTo("§aAster slot 7");
    }
}
