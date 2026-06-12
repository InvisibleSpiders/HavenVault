package dev.invisiblespiders.havenvault.plugin.backup;

import static org.assertj.core.api.Assertions.assertThat;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StorageBackupSystemTest {

    private static final Path V2_MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V2__storage_foundation.sql"
    );

    @TempDir
    Path tempDir;

    private DataSource migratedDataSource(String fileName) throws SQLException, IOException {
        DataSource dataSource = new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve(fileName));
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(Files.readString(V2_MIGRATION));
        }
        return dataSource;
    }

    private String readGzip(Path file) throws IOException {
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

    @Test
    void exportWritesEmptyArrayWhenNoSlots() throws SQLException, IOException {
        DataSource dataSource = migratedDataSource("empty.db");
        StorageSlotRepository repository = new StorageSlotRepository(dataSource);
        StorageBackupSystem system = new StorageBackupSystem(repository);

        Path outputFile = tempDir.resolve("storage.json.gz");
        system.export(outputFile);

        assertThat(outputFile).exists();
        String content = readGzip(outputFile);
        assertThat(content).isEqualTo("[]");
    }

    @Test
    void exportWritesValidGzipJson() throws SQLException, IOException {
        DataSource dataSource = migratedDataSource("slots.db");
        StorageSlotRepository repository = new StorageSlotRepository(dataSource);

        UUID playerId = UUID.randomUUID();
        repository.setSlotCount(playerId, 2);
        repository.setSlotCapacity(playerId, 0, Capacity.limited(64));
        repository.setSlotCapacity(playerId, 1, Capacity.limited(64));
        occupySlot(dataSource, playerId, 0, new byte[] {1, 2}, 64);

        StorageBackupSystem system = new StorageBackupSystem(repository);
        Path outputFile = tempDir.resolve("storage.json.gz");
        system.export(outputFile);

        assertThat(outputFile).exists();
        String content = readGzip(outputFile);
        assertThat(content).startsWith("[");
        assertThat(content).contains(playerId.toString());
        assertThat(content).contains("slotIndex");
        assertThat(content).contains("capacity");
        assertThat(content).contains("itemBlob");
        assertThat(content).contains("\"itemBlob\":\"AQI");
    }

    @Test
    void outputFileIsValidGzip() throws SQLException, IOException {
        DataSource dataSource = migratedDataSource("gzip.db");
        StorageSlotRepository repository = new StorageSlotRepository(dataSource);
        StorageBackupSystem system = new StorageBackupSystem(repository);

        Path outputFile = tempDir.resolve("storage.json.gz");
        system.export(outputFile);

        // GZIPInputStream constructor throws if not valid gzip
        try (GZIPInputStream gzip = new GZIPInputStream(Files.newInputStream(outputFile))) {
            gzip.readAllBytes();
        }
        // no exception = valid gzip
    }

    private static void occupySlot(
        DataSource dataSource,
        UUID playerId,
        int slotIndex,
        byte[] itemBlob,
        long quantity
    ) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                 UPDATE havenvault_storage_slots
                 SET item_fingerprint = ?,
                     item_blob = ?,
                     quantity = ?
                 WHERE player_id = ?
                   AND slot_index = ?
                 """)) {
            statement.setString(1, "fingerprint:" + slotIndex);
            statement.setBytes(2, itemBlob);
            statement.setLong(3, quantity);
            statement.setString(4, playerId.toString());
            statement.setInt(5, slotIndex);
            statement.executeUpdate();
        }
    }
}
