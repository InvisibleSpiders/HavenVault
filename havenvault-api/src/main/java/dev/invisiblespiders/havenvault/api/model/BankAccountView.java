package dev.invisiblespiders.havenvault.api.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record BankAccountView(
    UUID playerId,
    BigDecimal balance,
    BigDecimal balanceCap,
    BigDecimal currentInterestRate,
    int streakDays,
    Optional<LocalDate> lastAccrualDate
) {
    public BankAccountView {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(balance, "balance");
        Objects.requireNonNull(balanceCap, "balanceCap");
        Objects.requireNonNull(currentInterestRate, "currentInterestRate");
        Objects.requireNonNull(lastAccrualDate, "lastAccrualDate");
    }
}
