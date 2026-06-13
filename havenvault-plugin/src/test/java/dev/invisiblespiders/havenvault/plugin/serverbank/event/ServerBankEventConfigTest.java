package dev.invisiblespiders.havenvault.plugin.serverbank.event;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.math.BigDecimal;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ServerBankEventConfigTest {

    @Test
    void defaultsShipExampleEventsWithDifferentCostsAndActions() {
        ServerBankEventConfig config =
            ServerBankEventConfig.from(defaultConfig(), Logger.getAnonymousLogger());

        assertThat(config.enabledEvents())
            .extracting(ServerBankEventDefinition::id)
            .containsExactlyInAnyOrder(
                "community-payout",
                "item-giveaway",
                "interest-party",
                "command-celebration"
            );

        ServerBankEventDefinition payout = config.event("community-payout").orElseThrow();
        assertThat(payout.displayName()).isEqualTo("Community Payout");
        assertThat(payout.cost().type()).isEqualTo(ServerBankEventCost.Type.FIXED);
        assertThat(payout.cost().amount()).contains(new BigDecimal("10000.00"));
        assertThat(payout.actions()).extracting(ServerBankEventAction::type)
            .containsExactly(ServerBankEventAction.Type.BROADCAST, ServerBankEventAction.Type.PAY);

        ServerBankEventDefinition giveaway = config.event("item-giveaway").orElseThrow();
        assertThat(giveaway.cost().type()).isEqualTo(ServerBankEventCost.Type.RANGE);
        assertThat(giveaway.cost().min()).contains(new BigDecimal("15000.00"));
        assertThat(giveaway.cost().max()).contains(new BigDecimal("30000.00"));
        assertThat(giveaway.actions().getFirst().material()).contains(Material.DIAMOND);

        ServerBankEventDefinition boost = config.event("interest-party").orElseThrow();
        assertThat(boost.actions().getFirst().type()).isEqualTo(ServerBankEventAction.Type.INTEREST_BOOST);
        assertThat(boost.actions().getFirst().amount()).contains(new BigDecimal("0.0025"));

        ServerBankEventDefinition commands = config.event("command-celebration").orElseThrow();
        assertThat(commands.actions().getFirst().type()).isEqualTo(ServerBankEventAction.Type.CONSOLE_COMMAND);
        assertThat(commands.actions().getFirst().commands())
            .containsExactly("say {player} joined the Server Bank celebration");
    }

    @Test
    void skipsInvalidEventsWithoutDroppingValidEvents() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("server-bank.events.good.enabled", true);
        config.set("server-bank.events.good.display-name", "Good");
        config.set("server-bank.events.good.summary", "Works");
        config.set("server-bank.events.good.cost.type", "fixed");
        config.set("server-bank.events.good.cost.amount", "5.00");
        config.set("server-bank.events.good.actions", java.util.List.of(
            java.util.Map.of("type", "broadcast", "messages", java.util.List.of("hello"))
        ));
        config.set("server-bank.events.bad.enabled", true);
        config.set("server-bank.events.bad.display-name", "Bad");
        config.set("server-bank.events.bad.cost.type", "range");
        config.set("server-bank.events.bad.cost.min", "50.00");
        config.set("server-bank.events.bad.cost.max", "10.00");

        ServerBankEventConfig events =
            ServerBankEventConfig.from(config, Logger.getAnonymousLogger());

        assertThat(events.enabledEvents()).extracting(ServerBankEventDefinition::id)
            .containsExactly("good");
        assertThat(events.event("bad")).isEmpty();
    }

    private static YamlConfiguration defaultConfig() {
        return YamlConfiguration.loadConfiguration(new File("src/main/resources/config.yml"));
    }
}
