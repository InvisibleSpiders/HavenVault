package dev.invisiblespiders.havenvault.plugin.serverbank.vote;

import dev.invisiblespiders.havenvault.plugin.serverbank.event.ServerBankEventCost;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Locale;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

public record ServerBankVotingSettings(
    boolean enabled,
    Duration duration,
    int minimumVotes,
    BigDecimal passThreshold,
    int historyLimit,
    boolean allowAdminForceResolve,
    boolean allowVoteChange,
    boolean rerollEnabled,
    ServerBankEventCost rerollCost
) {

    public static ServerBankVotingSettings from(FileConfiguration config) {
        return new ServerBankVotingSettings(
            config.getBoolean("server-bank.voting.enabled", true),
            parseDuration(config.getString("server-bank.voting.duration", "5m"), Duration.ofMinutes(5)),
            Math.max(1, config.getInt("server-bank.voting.minimum-votes", 2)),
            threshold(config.getString("server-bank.voting.pass-threshold", "0.50")),
            Math.max(1, config.getInt("server-bank.voting.history-limit", 10)),
            config.getBoolean("server-bank.voting.allow-admin-force-resolve", true),
            config.getBoolean("server-bank.voting.allow-vote-change", false),
            config.getBoolean("server-bank.voting.reroll.enabled", true),
            rerollCost(config.getConfigurationSection("server-bank.voting.reroll.cost"))
        );
    }

    public static Duration parseDuration(String raw, Duration fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        try {
            long amount = Long.parseLong(normalized.substring(0, normalized.length() - 1));
            return switch (normalized.charAt(normalized.length() - 1)) {
                case 's' -> Duration.ofSeconds(amount);
                case 'm' -> Duration.ofMinutes(amount);
                case 'h' -> Duration.ofHours(amount);
                case 'd' -> Duration.ofDays(amount);
                default -> fallback;
            };
        } catch (NumberFormatException | StringIndexOutOfBoundsException exception) {
            return fallback;
        }
    }

    private static BigDecimal threshold(String raw) {
        try {
            BigDecimal value = new BigDecimal(raw);
            if (value.compareTo(BigDecimal.ZERO) < 0) return BigDecimal.ZERO;
            if (value.compareTo(BigDecimal.ONE) > 0) return BigDecimal.ONE;
            return value;
        } catch (NumberFormatException exception) {
            return new BigDecimal("0.50");
        }
    }

    private static ServerBankEventCost rerollCost(ConfigurationSection section) {
        if (section == null) return ServerBankEventCost.fixed(new BigDecimal("5000.00"));
        String type = section.getString("type", "fixed").trim().toLowerCase(Locale.ROOT);
        try {
            if (type.equals("range")) {
                BigDecimal min = new BigDecimal(section.getString("min", "5000.00"));
                BigDecimal max = new BigDecimal(section.getString("max", "5000.00"));
                if (min.compareTo(BigDecimal.ZERO) > 0 && max.compareTo(min) >= 0) {
                    return ServerBankEventCost.range(min, max);
                }
            }
            BigDecimal amount = new BigDecimal(section.getString("amount", "5000.00"));
            return amount.compareTo(BigDecimal.ZERO) > 0
                ? ServerBankEventCost.fixed(amount)
                : ServerBankEventCost.fixed(new BigDecimal("5000.00"));
        } catch (NumberFormatException exception) {
            return ServerBankEventCost.fixed(new BigDecimal("5000.00"));
        }
    }
}
