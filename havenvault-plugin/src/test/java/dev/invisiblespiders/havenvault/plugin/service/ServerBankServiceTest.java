package dev.invisiblespiders.havenvault.plugin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.persistence.bank.BankAccountRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRefundRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionType;
import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankLedgerResult;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankHistoryEntry;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankMilestoneChange;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankMilestones;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankRefundResult;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.logging.Logger;
import java.util.UUID;
import javax.sql.DataSource;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerBankServiceTest {
    private static final UUID PLAYER_ID =
        UUID.fromString("00000000-0000-0000-0000-000000000202");
    private static final Path MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V5__server_bank_foundation.sql"
    );
    private static final Path BANK_MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V3__bank_foundation.sql"
    );
    private static final Path REFUND_MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V6__server_bank_refunds.sql"
    );

    @TempDir
    private Path tempDir;

    private ServerBankRepository repository;
    private BankAccountRepository bankRepository;
    private HavenEconomyService economy;
    private ServerBankService service;

    @BeforeEach
    void setUp() throws Exception {
        DataSource dataSource = new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve("server-bank.db"));
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate(Files.readString(BANK_MIGRATION));
            s.executeUpdate(Files.readString(MIGRATION));
            s.executeUpdate(Files.readString(REFUND_MIGRATION));
        }
        repository = new ServerBankRepository(dataSource);
        bankRepository = new BankAccountRepository(dataSource);
        economy = mock(HavenEconomyService.class);
        when(economy.isMoneyAvailable()).thenReturn(true);
        service = new ServerBankService(repository, bankRepository, economy, ServerBankMilestones.empty());
    }

    @Test
    void donateWithdrawsWalletAndIncreasesServerBank() throws Exception {
        when(economy.withdraw(PLAYER_ID, 25.00)).thenReturn(true);

        VaultResult<ServerBankBalanceRecord> result = service.donate(
            PLAYER_ID,
            "SpiderFriend",
            new BigDecimal("25.00")
        );

        assertThat(result.succeeded()).isTrue();
        assertThat(result.value()).isPresent();
        assertThat(result.value().orElseThrow().balance()).isEqualByComparingTo(new BigDecimal("25.00"));
        verify(economy).isMoneyAvailable();
        verify(economy).withdraw(PLAYER_ID, 25.00);
    }

    @Test
    void donateFromBankWithdrawsPlayerBankAndIncreasesServerBank() throws Exception {
        bankRepository.applyDeposit(PLAYER_ID, new BigDecimal("100.00"));

        VaultResult<ServerBankLedgerResult> result = service.donateFromBank(
            PLAYER_ID,
            "SpiderFriend",
            new BigDecimal("40.00")
        );

        assertThat(result.succeeded()).isTrue();
        assertThat(result.value().orElseThrow().balance().balance()).isEqualByComparingTo(new BigDecimal("40.00"));
        assertThat(bankRepository.getOrCreate(PLAYER_ID).balance()).isEqualByComparingTo(new BigDecimal("60.00"));
        verifyNoMoreInteractions(economy);
    }

    @Test
    void donateDetailedReportsReachedMilestone() {
        ServerBankService milestoneService =
            new ServerBankService(repository, bankRepository, economy, milestonesWithStarter());
        when(economy.withdraw(PLAYER_ID, 100.00)).thenReturn(true);

        VaultResult<ServerBankLedgerResult> result = milestoneService.donateDetailed(
            PLAYER_ID,
            "SpiderFriend",
            new BigDecimal("100.00")
        );

        assertThat(result.succeeded()).isTrue();
        ServerBankMilestoneChange change = result.value().orElseThrow().milestoneChange().orElseThrow();
        assertThat(change.reached()).isTrue();
        assertThat(change.current().current().orElseThrow().id()).isEqualTo("starter");
    }

    @Test
    void donateRejectsAmountThatNormalizesToZero() {
        VaultResult<ServerBankBalanceRecord> result = service.donate(
            PLAYER_ID,
            "SpiderFriend",
            new BigDecimal("0.004")
        );

        assertThat(result.succeeded()).isFalse();
        assertThat(result.message()).contains("Amount must be positive");
        verify(economy).isMoneyAvailable();
        verifyNoMoreInteractions(economy);
    }

    @Test
    void donateUsesNormalizedAmountForWalletAndServerBank() {
        when(economy.withdraw(PLAYER_ID, 10.01)).thenReturn(true);

        VaultResult<ServerBankBalanceRecord> result = service.donate(
            PLAYER_ID,
            "SpiderFriend",
            new BigDecimal("10.005")
        );

        assertThat(result.succeeded()).isTrue();
        assertThat(result.value()).isPresent();
        assertThat(result.value().orElseThrow().balance()).isEqualByComparingTo(new BigDecimal("10.01"));
        verify(economy).isMoneyAvailable();
        verify(economy).withdraw(PLAYER_ID, 10.01);
    }

    @Test
    void donateUsesWithdrawAsAuthoritativeWalletCheck() {
        when(economy.withdraw(PLAYER_ID, 1.00)).thenReturn(true);

        VaultResult<ServerBankBalanceRecord> result = service.donate(
            PLAYER_ID,
            "SpiderFriend",
            new BigDecimal("1.00")
        );

        assertThat(result.succeeded()).isTrue();
        assertThat(result.value()).isPresent();
        assertThat(result.value().orElseThrow().balance()).isEqualByComparingTo(new BigDecimal("1.00"));
        verify(economy).isMoneyAvailable();
        verify(economy, never()).has(PLAYER_ID, 1.00);
        verify(economy).withdraw(PLAYER_ID, 1.00);
    }

    @Test
    void donateRejectsInsufficientWalletBalance() {
        when(economy.withdraw(PLAYER_ID, 25.00)).thenReturn(false);

        VaultResult<ServerBankBalanceRecord> result = service.donate(
            PLAYER_ID,
            "SpiderFriend",
            new BigDecimal("25.00")
        );

        assertThat(result.succeeded()).isFalse();
        assertThat(result.failure()).contains(VaultFailure.INSUFFICIENT_FUNDS);
        verify(economy).isMoneyAvailable();
        verify(economy).withdraw(PLAYER_ID, 25.00);
    }

    @Test
    void donateCompensatesWalletWhenRepositoryFailsAfterWithdrawal() throws Exception {
        ServerBankRepository failingRepository = mock(ServerBankRepository.class);
        when(failingRepository.balance()).thenReturn(new ServerBankBalanceRecord(BigDecimal.ZERO, Instant.EPOCH));
        when(failingRepository.recordDonation(PLAYER_ID, "SpiderFriend", new BigDecimal("25.00"), "donation"))
            .thenThrow(new SQLException("ledger offline"));
        ServerBankService failing = new ServerBankService(
            failingRepository,
            bankRepository,
            economy
        );
        when(economy.withdraw(PLAYER_ID, 25.00)).thenReturn(true);

        VaultResult<ServerBankBalanceRecord> result = failing.donate(
            PLAYER_ID,
            "SpiderFriend",
            new BigDecimal("25.00")
        );

        assertThat(result.succeeded()).isFalse();
        verify(economy).isMoneyAvailable();
        verify(economy).withdraw(PLAYER_ID, 25.00);
        verify(economy).deposit(PLAYER_ID, 25.00);
    }

    @Test
    void donateReportsWhenRepositoryFailsAndWalletCompensationFails() throws Exception {
        ServerBankRepository failingRepository = mock(ServerBankRepository.class);
        when(failingRepository.balance()).thenReturn(new ServerBankBalanceRecord(BigDecimal.ZERO, Instant.EPOCH));
        when(failingRepository.recordDonation(PLAYER_ID, "SpiderFriend", new BigDecimal("25.00"), "donation"))
            .thenThrow(new SQLException("ledger offline"));
        ServerBankService failing = new ServerBankService(
            failingRepository,
            bankRepository,
            economy
        );
        when(economy.withdraw(PLAYER_ID, 25.00)).thenReturn(true);
        when(economy.deposit(PLAYER_ID, 25.00)).thenReturn(false);

        VaultResult<ServerBankBalanceRecord> result = failing.donate(
            PLAYER_ID,
            "SpiderFriend",
            new BigDecimal("25.00")
        );

        assertThat(result.succeeded()).isFalse();
        assertThat(result.message()).contains("Wallet compensation failed");
        verify(economy).isMoneyAvailable();
        verify(economy).withdraw(PLAYER_ID, 25.00);
        verify(economy).deposit(PLAYER_ID, 25.00);
    }

    @Test
    void donateReportsWhenRepositoryFailsAndWalletCompensationThrows() throws Exception {
        ServerBankRepository failingRepository = mock(ServerBankRepository.class);
        when(failingRepository.balance()).thenReturn(new ServerBankBalanceRecord(BigDecimal.ZERO, Instant.EPOCH));
        when(failingRepository.recordDonation(PLAYER_ID, "SpiderFriend", new BigDecimal("25.00"), "donation"))
            .thenThrow(new SQLException("ledger offline"));
        ServerBankService failing = new ServerBankService(
            failingRepository,
            bankRepository,
            economy
        );
        when(economy.withdraw(PLAYER_ID, 25.00)).thenReturn(true);
        when(economy.deposit(PLAYER_ID, 25.00)).thenThrow(new IllegalStateException("economy offline"));

        VaultResult<ServerBankBalanceRecord> result = failing.donate(
            PLAYER_ID,
            "SpiderFriend",
            new BigDecimal("25.00")
        );

        assertThat(result.succeeded()).isFalse();
        assertThat(result.message()).contains("Wallet compensation failed");
        assertThat(result.message()).contains("economy offline");
        verify(economy).isMoneyAvailable();
        verify(economy).withdraw(PLAYER_ID, 25.00);
        verify(economy).deposit(PLAYER_ID, 25.00);
    }

    @Test
    void adminAdjustmentCanAddAndRemoveFunds() {
        service.adjust(new BigDecimal("100.00"), "Console", "seed");

        VaultResult<ServerBankBalanceRecord> result =
            service.adjust(new BigDecimal("-40.00"), "Console", "correction");

        assertThat(result.succeeded()).isTrue();
        assertThat(result.value()).isPresent();
        assertThat(result.value().orElseThrow().balance()).isEqualByComparingTo(new BigDecimal("60.00"));
    }

    @Test
    void adminAdjustmentRejectsNegativeResult() {
        VaultResult<ServerBankBalanceRecord> result =
            service.adjust(new BigDecimal("-1.00"), "Console", "too much");

        assertThat(result.succeeded()).isFalse();
        assertThat(result.message()).contains("Insufficient server-bank balance");
    }

    @Test
    void refundDonationPaysOriginalPlayerAndRecordsRefund() throws Exception {
        repository.recordDonation(PLAYER_ID, "SpiderFriend", new BigDecimal("25.00"), "donation");
        ServerBankTransactionRecord original = repository.recentTransactions(1).getFirst();
        when(economy.deposit(PLAYER_ID, 25.00)).thenReturn(true);

        VaultResult<ServerBankRefundResult> result =
            service.refundDonation(original.id(), "Admin", "mistake");

        assertThat(result.succeeded()).isTrue();
        ServerBankRefundResult refund = result.value().orElseThrow();
        assertThat(refund.original()).isEqualTo(original);
        assertThat(refund.balance().balance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(refund.refund().originalTransactionId()).isEqualTo(original.id());
        assertThat(repository.findRefundByOriginalTransactionId(original.id())).contains(refund.refund());
        assertThat(repository.recentTransactions(1).getFirst().type()).isEqualTo(ServerBankTransactionType.REFUND);
        verify(economy).isMoneyAvailable();
        verify(economy).deposit(PLAYER_ID, 25.00);
    }

    @Test
    void refundDonationRejectsUnknownTransaction() {
        VaultResult<ServerBankRefundResult> result =
            service.refundDonation(404, "Admin", "missing");

        assertThat(result.succeeded()).isFalse();
        assertThat(result.message()).contains("Unknown server-bank transaction");
        verifyNoMoreInteractions(economy);
    }

    @Test
    void refundDonationRejectsAdminAdjustmentWithoutPayingPlayer() throws Exception {
        repository.recordAdminAdjustment(new BigDecimal("25.00"), "Console", "seed");
        ServerBankTransactionRecord original = repository.recentTransactions(1).getFirst();

        VaultResult<ServerBankRefundResult> result =
            service.refundDonation(original.id(), "Admin", "mistake");

        assertThat(result.succeeded()).isFalse();
        assertThat(result.message()).contains("not refundable");
        verifyNoMoreInteractions(economy);
    }

    @Test
    void refundDonationRejectsAlreadyRefundedDonationBeforePayingAgain() throws Exception {
        repository.recordDonation(PLAYER_ID, "SpiderFriend", new BigDecimal("25.00"), "donation");
        ServerBankTransactionRecord original = repository.recentTransactions(1).getFirst();
        repository.recordRefund(original, "Admin", "first");

        VaultResult<ServerBankRefundResult> result =
            service.refundDonation(original.id(), "Admin", "second");

        assertThat(result.succeeded()).isFalse();
        assertThat(result.message()).contains("already refunded");
        verifyNoMoreInteractions(economy);
    }

    @Test
    void refundDonationLeavesLedgerUntouchedWhenEconomyPayoutFails() throws Exception {
        repository.recordDonation(PLAYER_ID, "SpiderFriend", new BigDecimal("25.00"), "donation");
        ServerBankTransactionRecord original = repository.recentTransactions(1).getFirst();
        when(economy.deposit(PLAYER_ID, 25.00)).thenReturn(false);

        VaultResult<ServerBankRefundResult> result =
            service.refundDonation(original.id(), "Admin", "mistake");

        assertThat(result.succeeded()).isFalse();
        assertThat(result.message()).contains("Economy payout failed");
        assertThat(repository.balance().balance()).isEqualByComparingTo(new BigDecimal("25.00"));
        assertThat(repository.findRefundByOriginalTransactionId(original.id())).isEmpty();
        verify(economy).isMoneyAvailable();
        verify(economy).deposit(PLAYER_ID, 25.00);
    }

    @Test
    void refundDonationCompensatesWalletWhenLedgerWriteFailsAfterPayout() throws Exception {
        ServerBankRepository failingRepository = mock(ServerBankRepository.class);
        ServerBankTransactionRecord original = refundCandidate();
        when(failingRepository.findTransaction(10L)).thenReturn(java.util.Optional.of(original));
        when(failingRepository.findRefundByOriginalTransactionId(10L)).thenReturn(java.util.Optional.empty());
        when(failingRepository.balance()).thenReturn(new ServerBankBalanceRecord(new BigDecimal("25.00"), Instant.EPOCH));
        when(failingRepository.recordRefund(original, "Admin", "mistake"))
            .thenThrow(new SQLException("ledger offline"));
        ServerBankService failing = new ServerBankService(failingRepository, bankRepository, economy);
        when(economy.deposit(PLAYER_ID, 25.00)).thenReturn(true);
        when(economy.withdraw(PLAYER_ID, 25.00)).thenReturn(true);

        VaultResult<ServerBankRefundResult> result =
            failing.refundDonation(10L, "Admin", "mistake");

        assertThat(result.succeeded()).isFalse();
        assertThat(result.message()).contains("ledger offline");
        verify(economy).isMoneyAvailable();
        verify(economy).deposit(PLAYER_ID, 25.00);
        verify(economy).withdraw(PLAYER_ID, 25.00);
    }

    @Test
    void refundDonationReportsManualReconciliationWhenCompensationFails() throws Exception {
        ServerBankRepository failingRepository = mock(ServerBankRepository.class);
        ServerBankTransactionRecord original = refundCandidate();
        when(failingRepository.findTransaction(10L)).thenReturn(java.util.Optional.of(original));
        when(failingRepository.findRefundByOriginalTransactionId(10L)).thenReturn(java.util.Optional.empty());
        when(failingRepository.balance()).thenReturn(new ServerBankBalanceRecord(new BigDecimal("25.00"), Instant.EPOCH));
        when(failingRepository.recordRefund(original, "Admin", "mistake"))
            .thenThrow(new SQLException("ledger offline"));
        ServerBankService failing = new ServerBankService(failingRepository, bankRepository, economy);
        when(economy.deposit(PLAYER_ID, 25.00)).thenReturn(true);
        when(economy.withdraw(PLAYER_ID, 25.00)).thenReturn(false);

        VaultResult<ServerBankRefundResult> result =
            failing.refundDonation(10L, "Admin", "mistake");

        assertThat(result.succeeded()).isFalse();
        assertThat(result.message()).contains("manual reconciliation");
        verify(economy).isMoneyAvailable();
        verify(economy).deposit(PLAYER_ID, 25.00);
        verify(economy).withdraw(PLAYER_ID, 25.00);
    }

    @Test
    void recentAdminDepositsReturnsNewestDonationRowsWithRefundStatus() throws Exception {
        UUID walletPlayer = UUID.fromString("00000000-0000-0000-0000-000000000808");
        UUID bankPlayer = UUID.fromString("00000000-0000-0000-0000-000000000909");
        repository.recordDonation(walletPlayer, "WalletPlayer", new BigDecimal("10.00"), "donation");
        ServerBankTransactionRecord refunded = repository.recentTransactions(1).getFirst();
        repository.recordAdminAdjustment(new BigDecimal("5.00"), "Console", "seed");
        repository.recordDonation(bankPlayer, "BankPlayer", new BigDecimal("20.00"), "bank-transfer");
        repository.recordRefund(refunded, "Admin", "mistake");

        VaultResult<List<ServerBankHistoryEntry>> result = service.recentAdminDeposits(10);

        assertThat(result.succeeded()).isTrue();
        assertThat(result.value().orElseThrow())
            .extracting(entry -> entry.transaction().playerName().orElseThrow())
            .containsExactly("BankPlayer", "WalletPlayer");
        assertThat(result.value().orElseThrow().get(0).refunded()).isFalse();
        assertThat(result.value().orElseThrow().get(1).refunded()).isTrue();
    }

    @Test
    void recentAdminTransactionsReturnsNewestLedgerRows() throws Exception {
        repository.recordAdminAdjustment(new BigDecimal("1.00"), "Console", "one");
        repository.recordAdminAdjustment(new BigDecimal("2.00"), "Console", "two");
        repository.recordAdminAdjustment(new BigDecimal("3.00"), "Console", "three");

        VaultResult<List<ServerBankHistoryEntry>> result = service.recentAdminTransactions(2);

        assertThat(result.succeeded()).isTrue();
        assertThat(result.value().orElseThrow())
            .extracting(entry -> entry.transaction().reason().orElseThrow())
            .containsExactly("three", "two");
    }

    private static ServerBankMilestones milestonesWithStarter() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("server-bank.milestones.starter.display-name", "Starter Fund");
        config.set("server-bank.milestones.starter.amount", "100.00");
        config.set("server-bank.milestones.starter.bonus-interest-rate", "0.0010");
        return ServerBankMilestones.from(config, Logger.getAnonymousLogger());
    }

    private static ServerBankTransactionRecord refundCandidate() {
        return new ServerBankTransactionRecord(
            10L,
            ServerBankTransactionType.PLAYER_DONATION,
            new BigDecimal("25.00"),
            new BigDecimal("25.00"),
            java.util.Optional.of(PLAYER_ID),
            java.util.Optional.of("SpiderFriend"),
            java.util.Optional.empty(),
            java.util.Optional.of("donation"),
            Instant.EPOCH
        );
    }
}
