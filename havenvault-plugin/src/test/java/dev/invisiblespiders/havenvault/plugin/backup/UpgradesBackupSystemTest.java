package dev.invisiblespiders.havenvault.plugin.backup;

import static org.assertj.core.api.Assertions.assertThat;

import dev.invisiblespiders.havenvault.plugin.persistence.bank.BankAccountRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import java.io.InputStreamReader;
import java.io.Reader;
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

class UpgradesBackupSystemTest {
    private static final Path V3_MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V3__bank_foundation.sql"
    );

    @TempDir
    Path tempDir;

    @Test
    void exportIncludesPurchasedUpgradeRows() throws Exception {
        DataSource dataSource = migratedDataSource();
        BankAccountRepository repository = new BankAccountRepository(dataSource);
        UUID playerId = UUID.randomUUID();
        repository.recordUpgrade(playerId, "extra-storage-1");

        Path outputFile = tempDir.resolve("upgrades.json.gz");
        new UpgradesBackupSystem(repository).export(outputFile);

        String content = readGzip(outputFile);
        assertThat(content).contains(playerId.toString());
        assertThat(content).contains("extra-storage-1");
    }

    private DataSource migratedDataSource() throws Exception {
        DataSource dataSource = new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve("upgrades.db"));
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(Files.readString(V3_MIGRATION));
        }
        return dataSource;
    }

    private static String readGzip(Path file) throws Exception {
        try (GZIPInputStream gzip = new GZIPInputStream(Files.newInputStream(file));
             Reader reader = new InputStreamReader(gzip, StandardCharsets.UTF_8)) {
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[4096];
            int read;
            while ((read = reader.read(buf)) != -1) {
                sb.append(buf, 0, read);
            }
            return sb.toString();
        }
    }
}
