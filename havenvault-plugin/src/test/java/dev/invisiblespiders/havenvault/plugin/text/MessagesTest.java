package dev.invisiblespiders.havenvault.plugin.text;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class MessagesTest {

    @Test
    void messageUsesConfiguredTextAndPlaceholderApi() {
        Player player = mock(Player.class);
        YamlConfiguration config = new YamlConfiguration();
        config.set("bank.balance", "&6%player_name% bank: &f{balance}");
        Messages messages = new Messages(() -> config, new TextFormatter((viewer, text) ->
            text.replace("%player_name%", "Aster")));

        String rendered = messages.render(player, "bank.balance", "fallback",
            Map.of("balance", "100.00"));

        assertThat(rendered).isEqualTo("§6Aster bank: §f100.00");
    }

    @Test
    void messageUsesFallbackWhenPathIsMissing() {
        Messages messages = new Messages(YamlConfiguration::new, TextFormatter.noop());

        String rendered = messages.render(null, "missing.path", "&cFallback {thing}",
            Map.of("thing", "value"));

        assertThat(rendered).isEqualTo("§cFallback value");
    }
}
