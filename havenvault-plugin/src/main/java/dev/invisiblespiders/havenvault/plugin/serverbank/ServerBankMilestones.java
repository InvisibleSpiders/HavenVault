package dev.invisiblespiders.havenvault.plugin.serverbank;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

public final class ServerBankMilestones {

    private static final ServerBankMilestones EMPTY = new ServerBankMilestones(List.of());

    private final List<ServerBankMilestone> milestones;

    private ServerBankMilestones(List<ServerBankMilestone> milestones) {
        this.milestones = List.copyOf(milestones);
    }

    public static ServerBankMilestones empty() {
        return EMPTY;
    }

    public static ServerBankMilestones from(FileConfiguration config, Logger logger) {
        Objects.requireNonNull(config, "config");
        Objects.requireNonNull(logger, "logger");
        ConfigurationSection section = config.getConfigurationSection("server-bank.milestones");
        if (section == null) return empty();

        List<ServerBankMilestone> parsed = new ArrayList<>();
        for (String id : section.getKeys(false)) {
            ConfigurationSection milestone = section.getConfigurationSection(id);
            if (milestone == null) continue;
            try {
                BigDecimal amount = decimal(milestone, "amount");
                BigDecimal bonusInterestRate = decimal(milestone, "bonus-interest-rate");
                if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                    logger.warning("Skipping server-bank milestone " + id + ": amount must be positive.");
                    continue;
                }
                if (bonusInterestRate.compareTo(BigDecimal.ZERO) < 0) {
                    logger.warning("Skipping server-bank milestone " + id + ": bonus-interest-rate must be non-negative.");
                    continue;
                }
                parsed.add(new ServerBankMilestone(
                    id,
                    milestone.getString("display-name", id),
                    amount,
                    bonusInterestRate
                ));
            } catch (NumberFormatException exception) {
                logger.warning("Skipping server-bank milestone " + id + ": " + exception.getMessage());
            }
        }
        parsed.sort(Comparator.comparing(ServerBankMilestone::amount));
        return parsed.isEmpty() ? empty() : new ServerBankMilestones(parsed);
    }

    public List<ServerBankMilestone> all() {
        return milestones;
    }

    public ServerBankMilestoneSnapshot snapshot(BigDecimal balance) {
        BigDecimal safeBalance = balance == null ? BigDecimal.ZERO : balance;
        Optional<ServerBankMilestone> current = Optional.empty();
        Optional<ServerBankMilestone> next = Optional.empty();
        for (ServerBankMilestone milestone : milestones) {
            if (milestone.amount().compareTo(safeBalance) <= 0) {
                current = Optional.of(milestone);
            } else {
                next = Optional.of(milestone);
                break;
            }
        }
        return new ServerBankMilestoneSnapshot(safeBalance, current, next);
    }

    private static BigDecimal decimal(ConfigurationSection section, String key) {
        String raw = section.getString(key);
        if (raw == null || raw.isBlank()) {
            throw new NumberFormatException(key + " is missing");
        }
        return new BigDecimal(raw.trim());
    }
}
