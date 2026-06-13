package dev.invisiblespiders.havenvault.plugin.serverbank.vote;

import static org.assertj.core.api.Assertions.assertThat;

import dev.invisiblespiders.havenvault.plugin.serverbank.event.ServerBankEventCost;
import dev.invisiblespiders.havenvault.plugin.serverbank.reward.ServerBankRewardSettings;
import java.io.File;
import java.math.BigDecimal;
import java.time.Duration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ServerBankVotingSettingsTest {

    @Test
    void defaultsEnableVotingRerollsAndRewardClaims() {
        YamlConfiguration config = defaultConfig();

        ServerBankVotingSettings voting = ServerBankVotingSettings.from(config);
        ServerBankRewardSettings rewards = ServerBankRewardSettings.from(config);

        assertThat(voting.enabled()).isTrue();
        assertThat(voting.duration()).isEqualTo(Duration.ofMinutes(5));
        assertThat(voting.minimumVotes()).isEqualTo(2);
        assertThat(voting.passThreshold()).isEqualByComparingTo(new BigDecimal("0.50"));
        assertThat(voting.historyLimit()).isEqualTo(10);
        assertThat(voting.allowAdminForceResolve()).isTrue();
        assertThat(voting.allowVoteChange()).isFalse();
        assertThat(voting.rerollEnabled()).isTrue();
        assertThat(voting.rerollCost().type()).isEqualTo(ServerBankEventCost.Type.FIXED);
        assertThat(voting.rerollCost().amount()).contains(new BigDecimal("5000.00"));

        assertThat(rewards.expireAfter()).isEqualTo(Duration.ofDays(7));
        assertThat(rewards.autoClaimOnLogin()).isTrue();
        assertThat(rewards.claimCommandEnabled()).isTrue();
    }

    @Test
    void configuredValuesAreClampedToSafeMinimums() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("server-bank.voting.enabled", false);
        config.set("server-bank.voting.duration", "30s");
        config.set("server-bank.voting.minimum-votes", 0);
        config.set("server-bank.voting.pass-threshold", "1.75");
        config.set("server-bank.voting.history-limit", -1);
        config.set("server-bank.voting.allow-vote-change", true);
        config.set("server-bank.voting.reroll.enabled", false);
        config.set("server-bank.rewards.expire-after", "2d");
        config.set("server-bank.rewards.auto-claim-on-login", false);
        config.set("server-bank.rewards.claim-command-enabled", false);

        ServerBankVotingSettings voting = ServerBankVotingSettings.from(config);
        ServerBankRewardSettings rewards = ServerBankRewardSettings.from(config);

        assertThat(voting.enabled()).isFalse();
        assertThat(voting.duration()).isEqualTo(Duration.ofSeconds(30));
        assertThat(voting.minimumVotes()).isEqualTo(1);
        assertThat(voting.passThreshold()).isEqualByComparingTo(BigDecimal.ONE);
        assertThat(voting.historyLimit()).isEqualTo(1);
        assertThat(voting.allowVoteChange()).isTrue();
        assertThat(voting.rerollEnabled()).isFalse();
        assertThat(rewards.expireAfter()).isEqualTo(Duration.ofDays(2));
        assertThat(rewards.autoClaimOnLogin()).isFalse();
        assertThat(rewards.claimCommandEnabled()).isFalse();
    }

    private static YamlConfiguration defaultConfig() {
        return YamlConfiguration.loadConfiguration(new File("src/main/resources/config.yml"));
    }
}
