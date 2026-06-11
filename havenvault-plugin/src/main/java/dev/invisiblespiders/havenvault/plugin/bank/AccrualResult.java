package dev.invisiblespiders.havenvault.plugin.bank;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Output of BankInterestEngine.compute — holds the values to write to the DB.
 * interest may be zero when already accrued today or balance is zero.
 */
public record AccrualResult(
    BigDecimal interest,
    int newStreakDays,
    BigDecimal newRateModifier,
    LocalDate accrualDate
) {}
