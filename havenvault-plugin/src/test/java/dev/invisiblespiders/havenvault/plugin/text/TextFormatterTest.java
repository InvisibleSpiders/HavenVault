package dev.invisiblespiders.havenvault.plugin.text;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.Map;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class TextFormatterTest {

    @Test
    void renderAppliesLocalVarsPlaceholderApiAndColorCodes() {
        Player player = mock(Player.class);
        TextFormatter formatter = new TextFormatter((viewer, text) ->
            text.replace("%player_name%", "Aster"));

        String rendered = formatter.render(player,
            "&aHello %player_name%, balance {balance}",
            Map.of("balance", "42"));

        assertThat(rendered).isEqualTo("§aHello Aster, balance 42");
    }

    @Test
    void renderLeavesPlaceholderApiTokensWhenNoPlayerIsAvailable() {
        TextFormatter formatter = new TextFormatter((viewer, text) ->
            text.replace("%player_name%", "Aster"));

        String rendered = formatter.render(null,
            "&7Console sees %player_name%",
            Map.of());

        assertThat(rendered).isEqualTo("§7Console sees %player_name%");
    }
}
