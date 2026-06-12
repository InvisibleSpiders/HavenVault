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
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerBankServiceTest {
    private static final UUID PLAYER_ID =
        UUID.fromString("00000000-0000-0000-0000-000000000202");
    private static final Path MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V5__server_bank_foundation.sql"
    );

    @TempDir
    private Path tempDir;

    private ServerBankRepository repository;
    private HavenEconomyService economy;
    private ServerBankService service;

    @BeforeEach
    void setUp() throws Exception {
        DataSource dataSource = new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve("server-bank.db"));
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate(Files.readString(MIGRATION));
        }
        repository = new ServerBankRepository(dataSource);
        economy = mock(HavenEconomyService.class);
        when(economy.isMoneyAvailable()).thenReturn(true);
        service = new ServerBankService(repository, economy);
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
        ServerBankService failing = new ServerBankService(
            new ServerBankRepository(new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve("missing-schema.db"))),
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
        ServerBankService failing = new ServerBankService(
            new ServerBankRepository(new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve("missing-schema.db"))),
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
        ServerBankService failing = new ServerBankService(
            new ServerBankRepository(new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve("missing-schema.db"))),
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
}
