package dev.invisiblespiders.havenvault.plugin.backup;

import static org.assertj.core.api.Assertions.assertThat;

import dev.invisiblespiders.havenvault.plugin.persistence.armory.ArmorySlotRepository;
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

class ArmoryBackupSystemTest {
    private static final Path V4_MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V4__armory_foundation.sql"
    );

    @TempDir
    Path tempDir;

    @Test
    void exportIncludesSerializedEquipmentBlob() throws Exception {
        DataSource dataSource = migratedDataSource();
        ArmorySlotRepository repository = new ArmorySlotRepository(dataSource);
        UUID playerId = UUID.randomUUID();
        repository.setSlotCount(playerId, 1);
        repository.saveItems(playerId, 0, new byte[] {1, 2});

        Path outputFile = tempDir.resolve("armory.json.gz");
        new ArmoryBackupSystem(repository).export(outputFile);

        String content = readGzip(outputFile);
        assertThat(content).contains(playerId.toString());
        assertThat(content).contains("itemsBlob");
        assertThat(content).contains("\"itemsBlob\":\"AQI");
    }

    private DataSource migratedDataSource() throws Exception {
        DataSource dataSource = new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve("armory.db"));
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(Files.readString(V4_MIGRATION));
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
