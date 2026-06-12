package dev.invisiblespiders.havenvault.plugin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.bank.BankInterestConfig;
import dev.invisiblespiders.havenvault.plugin.bank.BankInterestEngine;
import dev.invisiblespiders.havenvault.plugin.persistence.bank.BankAccountRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Clock;
import java.time.ZoneId;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BankServiceImplTest {
    private static final UUID PLAYER_ID =
        UUID.fromString("00000000-0000-0000-0000-000000000789");
    private static final Path BANK_MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V3__bank_foundation.sql"
    );

    @TempDir
    private Path tempDir;

    private BankAccountRepository repository;
    private HavenEconomyService economy;
    private BankServiceImpl service;

    @BeforeEach
    void setUp() throws Exception {
        DataSource dataSource = new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve("bank.db"));
        applyBankSchema(dataSource);
        repository = new BankAccountRepository(dataSource);
        economy = mock(HavenEconomyService.class);
        when(economy.isMoneyAvailable()).thenReturn(true);
        service = new BankServiceImpl(repository, economy, interestEngine());
    }

    @Test
    void withdrawRestoresBankBalanceWhenEconomyPayoutFails() throws Exception {
        repository.applyDeposit(PLAYER_ID, new BigDecimal("100.00"));
        when(economy.deposit(PLAYER_ID, 50.00)).thenReturn(false);

        VaultResult<BankAccountView> result = service.withdraw(PLAYER_ID, new BigDecimal("50.00"));

        assertThat(result.succeeded()).isFalse();
        assertThat(result.message()).contains("Economy deposit failed");
        assertThat(repository.getOrCreate(PLAYER_ID).balance())
            .isEqualByComparingTo(new BigDecimal("100.00"));
        verify(economy).deposit(PLAYER_ID, 50.00);
    }

    private static void applyBankSchema(DataSource dataSource) throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(Files.readString(BANK_MIGRATION));
        }
    }

    private static BankInterestEngine interestEngine() {
        BankInterestConfig config = new BankInterestConfig(
            new BigDecimal("0.0100"),
            new BigDecimal("0.0010"),
            new BigDecimal("0.0500"),
            2,
            7,
            new BigDecimal("1000000.00"),
            new BigDecimal("5000.00"),
            ZoneId.of("UTC")
        );
        return new BankInterestEngine(config, Clock.systemUTC());
    }
}
