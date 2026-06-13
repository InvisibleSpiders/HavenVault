package dev.invisiblespiders.havenvault.plugin.serverbank;

import static org.assertj.core.api.Assertions.assertThat;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ServerBankHistorySettingsTest {

    @Test
    void defaultsUseTenRowsAndEnableRefunds() {
        ServerBankHistorySettings settings = ServerBankHistorySettings.from(new YamlConfiguration());

        assertThat(settings.publicContributionsLimit()).isEqualTo(10);
        assertThat(settings.adminDepositsLimit()).isEqualTo(10);
        assertThat(settings.adminTransactionsLimit()).isEqualTo(10);
        assertThat(settings.refundsEnabled()).isTrue();
    }

    @Test
    void configuredLimitsAreClampedToAtLeastOne() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("server-bank.history.public-contributions-limit", 5);
        config.set("server-bank.history.admin-deposits-limit", 0);
        config.set("server-bank.history.admin-transactions-limit", -4);
        config.set("server-bank.refunds.enabled", false);

        ServerBankHistorySettings settings = ServerBankHistorySettings.from(config);

        assertThat(settings.publicContributionsLimit()).isEqualTo(5);
        assertThat(settings.adminDepositsLimit()).isEqualTo(1);
        assertThat(settings.adminTransactionsLimit()).isEqualTo(1);
        assertThat(settings.refundsEnabled()).isFalse();
    }
}
