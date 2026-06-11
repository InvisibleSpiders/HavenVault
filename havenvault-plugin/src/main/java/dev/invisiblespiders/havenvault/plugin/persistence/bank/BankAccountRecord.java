package dev.invisiblespiders.havenvault.plugin.persistence.bank;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record BankAccountRecord(
    UUID playerId,
    BigDecimal balance,
    BigDecimal balanceCap,
    int streakDays,
    BigDecimal rateModifier,
    Optional<LocalDate> lastAccrualDate
) {
    public BankAccountRecord {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(balance, "balance");
        Objects.requireNonNull(balanceCap, "balanceCap");
        Objects.requireNonNull(rateModifier, "rateModifier");
        Objects.requireNonNull(lastAccrualDate, "lastAccrualDate");
    }
}
