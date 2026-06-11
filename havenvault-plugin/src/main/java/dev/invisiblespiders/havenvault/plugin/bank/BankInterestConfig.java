package dev.invisiblespiders.havenvault.plugin.bank;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.Objects;
import org.bukkit.configuration.file.FileConfiguration;

public final class BankInterestConfig {

    private final BigDecimal baseRate;
    private final BigDecimal streakStep;
    private final BigDecimal maxRate;
    private final int missedDayPenaltyMultiplier;
    private final int maxOfflineAccrualDays;
    private final BigDecimal maxBalance;
    private final BigDecimal dailyInterestCap;
    private final ZoneId zoneId;

    public BankInterestConfig(
        BigDecimal baseRate,
        BigDecimal streakStep,
        BigDecimal maxRate,
        int missedDayPenaltyMultiplier,
        int maxOfflineAccrualDays,
        BigDecimal maxBalance,
        BigDecimal dailyInterestCap,
        ZoneId zoneId
    ) {
        this.baseRate = Objects.requireNonNull(baseRate, "baseRate");
        this.streakStep = Objects.requireNonNull(streakStep, "streakStep");
        this.maxRate = Objects.requireNonNull(maxRate, "maxRate");
        this.missedDayPenaltyMultiplier = missedDayPenaltyMultiplier;
        this.maxOfflineAccrualDays = maxOfflineAccrualDays;
        this.maxBalance = Objects.requireNonNull(maxBalance, "maxBalance");
        this.dailyInterestCap = Objects.requireNonNull(dailyInterestCap, "dailyInterestCap");
        this.zoneId = Objects.requireNonNull(zoneId, "zoneId");
    }

    public static BankInterestConfig from(FileConfiguration config) {
        BigDecimal baseRate = new BigDecimal(config.getString("bank.rates.daily-interest", "0.0100"));
        BigDecimal streakStep = new BigDecimal(config.getString("bank.rates.streak-step", "0.0010"));
        BigDecimal maxRate = new BigDecimal(config.getString("bank.rates.max-rate", "0.0500"));
        int penaltyMultiplier = config.getInt("bank.missed-day-penalty-multiplier", 2);
        int maxOfflineDays = config.getInt("bank.max-offline-accrual-days", 7);
        BigDecimal maxBalance = new BigDecimal(config.getString("bank.caps.max-balance", "1000000.00"));
        BigDecimal dailyCap = new BigDecimal(config.getString("bank.caps.daily-interest", "5000.00"));

        String tzString = config.getString("bank.timezone", "system");
        ZoneId zoneId = "system".equalsIgnoreCase(tzString)
            ? ZoneId.systemDefault()
            : ZoneId.of(tzString);

        return new BankInterestConfig(baseRate, streakStep, maxRate, penaltyMultiplier,
            maxOfflineDays, maxBalance, dailyCap, zoneId);
    }

    public BigDecimal baseRate() { return baseRate; }
    public BigDecimal streakStep() { return streakStep; }
    public BigDecimal maxRate() { return maxRate; }
    public int missedDayPenaltyMultiplier() { return missedDayPenaltyMultiplier; }
    public int maxOfflineAccrualDays() { return maxOfflineAccrualDays; }
    public BigDecimal maxBalance() { return maxBalance; }
    public BigDecimal dailyInterestCap() { return dailyInterestCap; }
    public ZoneId zoneId() { return zoneId; }
}
