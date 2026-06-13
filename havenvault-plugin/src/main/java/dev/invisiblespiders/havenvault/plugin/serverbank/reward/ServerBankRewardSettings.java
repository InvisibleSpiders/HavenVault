package dev.invisiblespiders.havenvault.plugin.serverbank.reward;

import dev.invisiblespiders.havenvault.plugin.serverbank.vote.ServerBankVotingSettings;
import java.time.Duration;
import org.bukkit.configuration.file.FileConfiguration;

public record ServerBankRewardSettings(
    Duration expireAfter,
    boolean autoClaimOnLogin,
    boolean claimCommandEnabled
) {

    public static ServerBankRewardSettings from(FileConfiguration config) {
        return new ServerBankRewardSettings(
            ServerBankVotingSettings.parseDuration(
                config.getString("server-bank.rewards.expire-after", "7d"),
                Duration.ofDays(7)
            ),
            config.getBoolean("server-bank.rewards.auto-claim-on-login", true),
            config.getBoolean("server-bank.rewards.claim-command-enabled", true)
        );
    }
}
