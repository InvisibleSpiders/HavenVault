package dev.invisiblespiders.havenvault.plugin.bank;

import dev.invisiblespiders.havenvault.plugin.persistence.bank.BankAccountRecord;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Pure stateless interest computation. Clock-injectable for deterministic testing.
 *
 * Interest model:
 *   effectiveRate = baseRate + rateModifier  (rateModifier ∈ [0, maxRate - baseRate])
 *   Each eligible login day:  streak++, rateModifier += streakStep (capped at maxRate - baseRate)
 *   Each missed day (up to maxOfflineDays): streak -= penaltyMultiplier,
 *                                           rateModifier -= streakStep * penaltyMultiplier
 *   interest = balance * effectiveRate, capped by dailyInterestCap and (maxBalance - balance)
 */
public final class BankInterestEngine {

    private final BankInterestConfig config;
    private final Clock clock;

    public BankInterestEngine(BankInterestConfig config, Clock clock) {
        this.config = Objects.requireNonNull(config, "config");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Computes the accrual for today. Returns an AccrualResult with interest == ZERO
     * if the account has already been accrued today or there is nothing to accrue.
     */
    public AccrualResult compute(BankAccountRecord account) {
        return compute(account, BigDecimal.ZERO);
    }

    public AccrualResult compute(BankAccountRecord account, BigDecimal additionalRate) {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(additionalRate, "additionalRate");
        LocalDate today = LocalDate.now(clock.withZone(config.zoneId()));

        if (account.lastAccrualDate().map(d -> !d.isBefore(today)).orElse(false)) {
            return noAccrual(account, today);
        }

        int missedDays = computeMissedDays(account.lastAccrualDate().orElse(null), today);
        int cappedMissedDays = Math.min(missedDays, config.maxOfflineAccrualDays());

        int newStreak = applyMissedDayPenalty(account.streakDays(), cappedMissedDays);
        newStreak = newStreak + 1; // today's login

        BigDecimal newRateModifier = applyMissedDayPenaltyToRate(
            account.rateModifier(), cappedMissedDays);
        newRateModifier = newRateModifier.add(config.streakStep());
        BigDecimal maxModifier = config.maxRate().subtract(config.baseRate());
        newRateModifier = newRateModifier.min(maxModifier).max(BigDecimal.ZERO);

        BigDecimal effectiveRate = config.baseRate()
            .add(newRateModifier)
            .add(additionalRate.max(BigDecimal.ZERO));
        BigDecimal interest = account.balance()
            .multiply(effectiveRate)
            .setScale(2, RoundingMode.HALF_UP);
        interest = interest.min(config.dailyInterestCap());
        BigDecimal headroom = config.maxBalance().subtract(account.balance());
        interest = interest.min(headroom).max(BigDecimal.ZERO);

        return new AccrualResult(interest, newStreak, newRateModifier, today);
    }

    private int computeMissedDays(LocalDate lastAccrualDate, LocalDate today) {
        if (lastAccrualDate == null) return 0;
        long daysBetween = lastAccrualDate.until(today).getDays();
        return (int) Math.max(0, daysBetween - 1);
    }

    private int applyMissedDayPenalty(int currentStreak, int missedDays) {
        int penalty = missedDays * config.missedDayPenaltyMultiplier();
        return Math.max(0, currentStreak - penalty);
    }

    private BigDecimal applyMissedDayPenaltyToRate(BigDecimal currentModifier, int missedDays) {
        if (missedDays == 0) return currentModifier;
        BigDecimal penaltyRate = config.streakStep()
            .multiply(BigDecimal.valueOf((long) missedDays * config.missedDayPenaltyMultiplier()));
        return currentModifier.subtract(penaltyRate).max(BigDecimal.ZERO);
    }

    private static AccrualResult noAccrual(BankAccountRecord account, LocalDate today) {
        return new AccrualResult(
            BigDecimal.ZERO,
            account.streakDays(),
            account.rateModifier(),
            today
        );
    }
}
