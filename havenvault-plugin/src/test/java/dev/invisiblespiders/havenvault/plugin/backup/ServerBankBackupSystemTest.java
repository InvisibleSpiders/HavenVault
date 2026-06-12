package dev.invisiblespiders.havenvault.plugin.backup;

import static org.assertj.core.api.Assertions.assertThat;

import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerBankBackupSystemTest {
    private static final Path MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V5__server_bank_foundation.sql"
    );

    @TempDir
    private Path tempDir;

    @Test
    void exportWritesBalanceAndTransactions() throws Exception {
        DataSource dataSource = new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve("server-bank.db"));
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate(Files.readString(MIGRATION));
        }
        ServerBankRepository repository = new ServerBankRepository(dataSource);
        repository.recordDonation(
            UUID.fromString("00000000-0000-0000-0000-000000000303"),
            "SpiderFriend",
            new BigDecimal("45.00"),
            "test"
        );
        Path output = tempDir.resolve("server-bank.json.gz");

        new ServerBankBackupSystem(repository).export(output);

        String json;
        try (GZIPInputStream gzip = new GZIPInputStream(Files.newInputStream(output));
             InputStreamReader reader = new InputStreamReader(gzip, StandardCharsets.UTF_8)) {
            StringBuilder builder = new StringBuilder();
            char[] buffer = new char[1024];
            int read;
            while ((read = reader.read(buffer)) != -1) {
                builder.append(buffer, 0, read);
            }
            json = builder.toString();
        }
        assertThat(json).contains("\"balance\":\"45\"");
        assertThat(json).contains("\"type\":\"PLAYER_DONATION\"");
        assertThat(json).contains("\"playerName\":\"SpiderFriend\"");
    }

    @Test
    void exportWritesNonTwoScaleMoneyAsPlainStrings() throws Exception {
        DataSource dataSource = new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve("server-bank.db"));
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate(Files.readString(MIGRATION));
        }
        ServerBankRepository repository = new ServerBankRepository(dataSource);
        repository.recordDonation(
            UUID.fromString("00000000-0000-0000-0000-000000000404"),
            "ScaleFriend",
            new BigDecimal("45.123"),
            "test"
        );
        Path output = tempDir.resolve("server-bank-precise.json.gz");

        new ServerBankBackupSystem(repository).export(output);

        String json;
        try (GZIPInputStream gzip = new GZIPInputStream(Files.newInputStream(output));
             InputStreamReader reader = new InputStreamReader(gzip, StandardCharsets.UTF_8)) {
            StringBuilder builder = new StringBuilder();
            char[] buffer = new char[1024];
            int read;
            while ((read = reader.read(buffer)) != -1) {
                builder.append(buffer, 0, read);
            }
            json = builder.toString();
        }
        assertThat(json).contains("\"balance\":\"45.123\"");
        assertThat(json).contains("\"amount\":\"45.123\"");
    }

    @Test
    void exportIncludesTransactionsOlderThanRecentHistoryLimit() throws Exception {
        DataSource dataSource = new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve("server-bank-full.db"));
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate(Files.readString(MIGRATION));
        }
        ServerBankRepository repository = new ServerBankRepository(dataSource);
        repository.recordAdminAdjustment(new BigDecimal("1.00"), "Console", "oldest-row");
        for (int i = 0; i < 100; i++) {
            repository.recordAdminAdjustment(new BigDecimal("1.00"), "Console", "newer-row-" + i);
        }
        Path output = tempDir.resolve("server-bank-full.json.gz");

        new ServerBankBackupSystem(repository).export(output);

        String json;
        try (GZIPInputStream gzip = new GZIPInputStream(Files.newInputStream(output));
             InputStreamReader reader = new InputStreamReader(gzip, StandardCharsets.UTF_8)) {
            StringBuilder builder = new StringBuilder();
            char[] buffer = new char[1024];
            int read;
            while ((read = reader.read(buffer)) != -1) {
                builder.append(buffer, 0, read);
            }
            json = builder.toString();
        }
        assertThat(json).contains("\"reason\":\"oldest-row\"");
        assertThat(json).contains("\"reason\":\"newer-row-99\"");
    }
}
