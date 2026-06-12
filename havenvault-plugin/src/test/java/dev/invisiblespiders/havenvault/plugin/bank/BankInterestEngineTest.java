package dev.invisiblespiders.havenvault.plugin.bank;

import static org.assertj.core.api.Assertions.assertThat;

import dev.invisiblespiders.havenvault.plugin.persistence.bank.BankAccountRecord;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BankInterestEngineTest {

    private static final UUID PLAYER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final ZoneId UTC = ZoneId.of("UTC");

    // Config: base 1%, step 0.1%, max 5%, penalty×2, maxOffline=7, maxBal=1000000, dailyCap=5000
    private static final BankInterestConfig CONFIG = new BankInterestConfig(
        new BigDecimal("0.0100"),
        new BigDecimal("0.0010"),
        new BigDecimal("0.0500"),
        2,
        7,
        new BigDecimal("1000000.00"),
        new BigDecimal("5000.00"),
        UTC
    );

    private BankInterestEngine engineFor(LocalDate today) {
        Clock fixed = Clock.fixed(
            today.atStartOfDay(UTC).toInstant(), UTC);
        return new BankInterestEngine(CONFIG, fixed);
    }

    private BankAccountRecord account(BigDecimal balance, int streak, BigDecimal rateModifier,
                                      LocalDate lastAccrual) {
        return new BankAccountRecord(PLAYER, balance, new BigDecimal("1000000.00"),
            streak, rateModifier, Optional.ofNullable(lastAccrual));
    }

    @Test
    void firstLoginWithZeroBalanceEarnsZeroInterest() {
        BankInterestEngine engine = engineFor(LocalDate.of(2026, 6, 10));
        BankAccountRecord acc = account(BigDecimal.ZERO, 0, BigDecimal.ZERO, null);

        AccrualResult result = engine.compute(acc);

        assertThat(result.interest()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(result.newStreakDays()).isEqualTo(1);
    }

    @Test
    void firstLoginWithBalanceEarnsBaseRateInterest() {
        BankInterestEngine engine = engineFor(LocalDate.of(2026, 6, 10));
        BankAccountRecord acc = account(new BigDecimal("1000.00"), 0, BigDecimal.ZERO, null);

        AccrualResult result = engine.compute(acc);

        // interest = 1000 * (0.01 + 0.001) = 11.00
        assertThat(result.interest()).isEqualByComparingTo(new BigDecimal("11.00"));
        assertThat(result.newStreakDays()).isEqualTo(1);
        assertThat(result.newRateModifier()).isEqualByComparingTo(new BigDecimal("0.0010"));
    }

    @Test
    void serverBankBonusAddsOnTopOfPersonalRate() {
        BankInterestEngine engine = engineFor(LocalDate.of(2026, 6, 10));
        BankAccountRecord acc = account(new BigDecimal("1000.00"), 40,
            new BigDecimal("0.0400"), LocalDate.of(2026, 6, 9));

        AccrualResult result = engine.compute(acc, new BigDecimal("0.0100"));

        assertThat(result.newRateModifier()).isEqualByComparingTo(new BigDecimal("0.0400"));
        assertThat(result.interest()).isEqualByComparingTo(new BigDecimal("60.00"));
    }

    @Test
    void streakAccumulatesRateModifierOverDays() {
        LocalDate day1 = LocalDate.of(2026, 6, 10);
        LocalDate day2 = LocalDate.of(2026, 6, 11);

        BankInterestEngine engine = engineFor(day2);
        // Day 1 result: streak=1, modifier=0.001
        BankAccountRecord acc = account(new BigDecimal("1000.00"), 1,
            new BigDecimal("0.0010"), day1);

        AccrualResult result = engine.compute(acc);

        // rate = 0.01 + 0.002 = 0.012 on day 2
        assertThat(result.newStreakDays()).isEqualTo(2);
        assertThat(result.newRateModifier()).isEqualByComparingTo(new BigDecimal("0.0020"));
        assertThat(result.interest()).isEqualByComparingTo(new BigDecimal("12.00"));
    }

    @Test
    void alreadyAccruedTodayReturnsZeroInterest() {
        LocalDate today = LocalDate.of(2026, 6, 10);
        BankInterestEngine engine = engineFor(today);
        BankAccountRecord acc = account(new BigDecimal("1000.00"), 5,
            new BigDecimal("0.0050"), today);

        AccrualResult result = engine.compute(acc);

        assertThat(result.interest()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(result.newStreakDays()).isEqualTo(5);
    }

    @Test
    void oneMissedDayReducesStreakByPenaltyMultiplier() {
        LocalDate lastLogin = LocalDate.of(2026, 6, 8); // missed June 9
        LocalDate today = LocalDate.of(2026, 6, 10);
        BankInterestEngine engine = engineFor(today);
        // streak=5, modifier=0.005 before missed day
        BankAccountRecord acc = account(new BigDecimal("1000.00"), 5,
            new BigDecimal("0.0050"), lastLogin);

        AccrualResult result = engine.compute(acc);

        // 1 missed day × penalty=2 → streak drops by 2, then +1 for today = 5-2+1=4
        assertThat(result.newStreakDays()).isEqualTo(4);
        // modifier: 0.005 - (1*2*0.001) = 0.003, then +0.001 = 0.004
        assertThat(result.newRateModifier()).isEqualByComparingTo(new BigDecimal("0.0040"));
    }

    @Test
    void twoMissedDaysReduceStreakCorrectly() {
        LocalDate lastLogin = LocalDate.of(2026, 6, 7); // missed 8, 9
        LocalDate today = LocalDate.of(2026, 6, 10);
        BankInterestEngine engine = engineFor(today);
        BankAccountRecord acc = account(new BigDecimal("1000.00"), 4,
            new BigDecimal("0.0040"), lastLogin);

        AccrualResult result = engine.compute(acc);

        // 2 missed × 2 = 4 penalty, streak = max(0, 4-4)+1 = 1
        assertThat(result.newStreakDays()).isEqualTo(1);
        // modifier: max(0, 0.004 - 2*2*0.001) + 0.001 = max(0, 0) + 0.001 = 0.001
        assertThat(result.newRateModifier()).isEqualByComparingTo(new BigDecimal("0.0010"));
    }

    @Test
    void streakAndModifierFloorAtZero() {
        LocalDate lastLogin = LocalDate.of(2026, 6, 1); // many missed days
        LocalDate today = LocalDate.of(2026, 6, 10);
        BankInterestEngine engine = engineFor(today);
        BankAccountRecord acc = account(new BigDecimal("1000.00"), 1,
            new BigDecimal("0.0010"), lastLogin);

        AccrualResult result = engine.compute(acc);

        // 8 missed days, but capped at max-offline=7 → 7*2=14 penalty, max(0,1-14)+1=1
        assertThat(result.newStreakDays()).isEqualTo(1);
        assertThat(result.newRateModifier()).isEqualByComparingTo(new BigDecimal("0.0010"));
    }

    @Test
    void interestCappedByDailyInterestCap() {
        BankInterestConfig capConfig = new BankInterestConfig(
            new BigDecimal("0.0100"),
            new BigDecimal("0.0010"),
            new BigDecimal("0.0500"),
            2, 7,
            new BigDecimal("1000000.00"),
            new BigDecimal("5.00"), // tiny daily cap
            UTC
        );
        BankInterestEngine engine = new BankInterestEngine(capConfig,
            Clock.fixed(Instant.parse("2026-06-10T00:00:00Z"), UTC));
        BankAccountRecord acc = account(new BigDecimal("10000.00"), 0, BigDecimal.ZERO, null);

        AccrualResult result = engine.compute(acc);

        assertThat(result.interest()).isEqualByComparingTo(new BigDecimal("5.00"));
    }

    @Test
    void interestCappedByBalanceCap() {
        BankInterestConfig capConfig = new BankInterestConfig(
            new BigDecimal("0.0100"),
            new BigDecimal("0.0010"),
            new BigDecimal("0.0500"),
            2, 7,
            new BigDecimal("1000.00"), // balance cap = 1000
            new BigDecimal("5000.00"),
            UTC
        );
        BankInterestEngine engine = new BankInterestEngine(capConfig,
            Clock.fixed(Instant.parse("2026-06-10T00:00:00Z"), UTC));
        // balance = 999, so only 1.00 of headroom
        BankAccountRecord acc = new BankAccountRecord(PLAYER,
            new BigDecimal("999.00"), new BigDecimal("1000.00"),
            0, BigDecimal.ZERO, Optional.empty());

        AccrualResult result = engine.compute(acc);

        assertThat(result.interest()).isEqualByComparingTo(new BigDecimal("1.00"));
    }

    @Test
    void rateModifierCappedAtMaxRateMinusBase() {
        LocalDate today = LocalDate.of(2026, 6, 10);
        BankInterestEngine engine = engineFor(today);
        // rateModifier already at max (0.04)
        BankAccountRecord acc = account(new BigDecimal("1000.00"), 40,
            new BigDecimal("0.0400"),
            LocalDate.of(2026, 6, 9));

        AccrualResult result = engine.compute(acc);

        assertThat(result.newRateModifier()).isEqualByComparingTo(new BigDecimal("0.0400"));
    }

    @Test
    void accrualDateSetToToday() {
        LocalDate today = LocalDate.of(2026, 6, 10);
        BankInterestEngine engine = engineFor(today);
        BankAccountRecord acc = account(new BigDecimal("100.00"), 0, BigDecimal.ZERO, null);

        AccrualResult result = engine.compute(acc);

        assertThat(result.accrualDate()).isEqualTo(today);
    }
}
