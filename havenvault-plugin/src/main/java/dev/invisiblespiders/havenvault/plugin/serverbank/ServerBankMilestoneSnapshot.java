package dev.invisiblespiders.havenvault.plugin.serverbank;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;

public record ServerBankMilestoneSnapshot(
    BigDecimal balance,
    Optional<ServerBankMilestone> current,
    Optional<ServerBankMilestone> next
) {
    public ServerBankMilestoneSnapshot {
        Objects.requireNonNull(balance, "balance");
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(next, "next");
    }

    public BigDecimal bonusInterestRate() {
        return current.map(ServerBankMilestone::bonusInterestRate).orElse(BigDecimal.ZERO);
    }

    public Optional<BigDecimal> remainingToNext() {
        return next.map(milestone -> milestone.amount().subtract(balance).max(BigDecimal.ZERO));
    }
}
