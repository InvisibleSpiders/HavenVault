package dev.invisiblespiders.havenvault.plugin.persistence.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BankAccountRepositoryTest {

    private static final Path V3_MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V3__bank_foundation.sql"
    );

    @TempDir
    private Path tempDir;

    @Test
    void getOrCreateReturnsDefaultAccountForNewPlayer() throws Exception {
        UUID playerId = UUID.randomUUID();
        BankAccountRepository repo = new BankAccountRepository(migratedDataSource("new-player.db"));

        BankAccountRecord account = repo.getOrCreate(playerId);

        assertThat(account.playerId()).isEqualTo(playerId);
        assertThat(account.balance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(account.streakDays()).isZero();
        assertThat(account.rateModifier()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(account.lastAccrualDate()).isEmpty();
    }

    @Test
    void getOrCreateIsIdempotent() throws Exception {
        UUID playerId = UUID.randomUUID();
        BankAccountRepository repo = new BankAccountRepository(migratedDataSource("idempotent.db"));

        BankAccountRecord first = repo.getOrCreate(playerId);
        BankAccountRecord second = repo.getOrCreate(playerId);

        assertThat(first).isEqualTo(second);
    }

    @Test
    void applyDepositIncreasesBalance() throws Exception {
        UUID playerId = UUID.randomUUID();
        BankAccountRepository repo = new BankAccountRepository(migratedDataSource("deposit.db"));
        repo.getOrCreate(playerId);

        BankAccountRecord result = repo.applyDeposit(playerId, new BigDecimal("100.00"));

        assertThat(result.balance()).isEqualByComparingTo(new BigDecimal("100.00"));
    }

    @Test
    void applyDepositMultipleTimesAccumulates() throws Exception {
        UUID playerId = UUID.randomUUID();
        BankAccountRepository repo = new BankAccountRepository(migratedDataSource("deposit-accum.db"));
        repo.getOrCreate(playerId);

        repo.applyDeposit(playerId, new BigDecimal("100.00"));
        BankAccountRecord result = repo.applyDeposit(playerId, new BigDecimal("50.00"));

        assertThat(result.balance()).isEqualByComparingTo(new BigDecimal("150.00"));
    }

    @Test
    void applyDepositThrowsWhenCapExceeded() throws Exception {
        UUID playerId = UUID.randomUUID();
        DataSource ds = migratedDataSource("deposit-cap.db");
        BankAccountRepository repo = new BankAccountRepository(ds);
        repo.getOrCreate(playerId);
        // Set balance to cap via direct SQL
        try (Connection c = ds.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate(
                "UPDATE havenvault_bank_accounts SET balance = balance_cap WHERE player_id = '"
                    + playerId + "'");
        }

        assertThatThrownBy(() -> repo.applyDeposit(playerId, new BigDecimal("1.00")))
            .isInstanceOf(BankCapExceededException.class);
    }

    @Test
    void applyWithdrawalDecreasesBalance() throws Exception {
        UUID playerId = UUID.randomUUID();
        BankAccountRepository repo = new BankAccountRepository(migratedDataSource("withdraw.db"));
        repo.getOrCreate(playerId);
        repo.applyDeposit(playerId, new BigDecimal("200.00"));

        BankAccountRecord result = repo.applyWithdrawal(playerId, new BigDecimal("75.00"));

        assertThat(result.balance()).isEqualByComparingTo(new BigDecimal("125.00"));
    }

    @Test
    void applyWithdrawalThrowsOnInsufficientBalance() throws Exception {
        UUID playerId = UUID.randomUUID();
        BankAccountRepository repo = new BankAccountRepository(migratedDataSource("withdraw-insufficient.db"));
        repo.getOrCreate(playerId);

        assertThatThrownBy(() -> repo.applyWithdrawal(playerId, new BigDecimal("1.00")))
            .isInstanceOf(InsufficientBankBalanceException.class);
    }

    @Test
    void applyAccrualUpdatesAllFields() throws Exception {
        UUID playerId = UUID.randomUUID();
        BankAccountRepository repo = new BankAccountRepository(migratedDataSource("accrual.db"));
        repo.getOrCreate(playerId);

        LocalDate today = LocalDate.of(2026, 6, 10);
        BankAccountRecord result = repo.applyAccrual(
            playerId,
            new BigDecimal("5.00"),
            3,
            new BigDecimal("0.0030"),
            today
        );

        assertThat(result.balance()).isEqualByComparingTo(new BigDecimal("5.00"));
        assertThat(result.streakDays()).isEqualTo(3);
        assertThat(result.rateModifier()).isEqualByComparingTo(new BigDecimal("0.0030"));
        assertThat(result.lastAccrualDate()).contains(today);
    }

    @Test
    void findAccountReturnsEmptyForMissingPlayer() throws Exception {
        BankAccountRepository repo = new BankAccountRepository(migratedDataSource("find-missing.db"));

        assertThat(repo.findAccount(UUID.randomUUID())).isEmpty();
    }

    @Test
    void setBalanceCapUpdatesCapField() throws Exception {
        UUID playerId = UUID.randomUUID();
        BankAccountRepository repo = new BankAccountRepository(migratedDataSource("set-cap.db"));
        repo.getOrCreate(playerId);

        BankAccountRecord result = repo.setBalanceCap(playerId, new BigDecimal("50000.00"));

        assertThat(result.balanceCap()).isEqualByComparingTo(new BigDecimal("50000.00"));
    }

    @Test
    void increaseBankCapAddsDelta() throws Exception {
        UUID playerId = UUID.randomUUID();
        BankAccountRepository repo = new BankAccountRepository(migratedDataSource("increase-cap.db"));
        repo.getOrCreate(playerId);

        BankAccountRecord result = repo.increaseBankCap(playerId, new BigDecimal("500000.00"));

        assertThat(result.balanceCap()).isEqualByComparingTo(new BigDecimal("1500000.00"));
    }

    @Test
    void recordAndFindUpgrades() throws Exception {
        UUID playerId = UUID.randomUUID();
        BankAccountRepository repo = new BankAccountRepository(migratedDataSource("upgrades.db"));
        repo.getOrCreate(playerId);

        assertThat(repo.findPurchasedUpgrades(playerId)).isEmpty();

        repo.recordUpgrade(playerId, "bank-cap-1");
        repo.recordUpgrade(playerId, "extra-storage-1");

        assertThat(repo.findPurchasedUpgrades(playerId))
            .containsExactly("bank-cap-1", "extra-storage-1");
    }

    @Test
    void recordUpgradeIsIdempotent() throws Exception {
        UUID playerId = UUID.randomUUID();
        BankAccountRepository repo = new BankAccountRepository(migratedDataSource("upgrade-idem.db"));
        repo.getOrCreate(playerId);

        repo.recordUpgrade(playerId, "bank-cap-1");
        repo.recordUpgrade(playerId, "bank-cap-1"); // should not throw or duplicate

        assertThat(repo.findPurchasedUpgrades(playerId)).hasSize(1);
    }

    private DataSource migratedDataSource(String fileName) throws Exception {
        DataSource ds = new DriverManagerDataSource(
            "jdbc:sqlite:" + tempDir.resolve(fileName));
        try (Connection c = ds.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate(Files.readString(V3_MIGRATION));
        }
        return ds;
    }
}
