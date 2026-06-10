package dev.invisiblespiders.havenvault.plugin.persistence.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StorageSlotRepositoryTest {
    private static final Path V2_MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V2__storage_foundation.sql"
    );

    @TempDir
    private Path tempDir;

    @Test
    void constructorsRejectNullDependencies() {
        UUID playerId = UUID.randomUUID();

        assertThatNullPointerException()
            .isThrownBy(() -> new StorageSlotRecord(
                null,
                0,
                Optional.empty(),
                0,
                Capacity.unlimited()
            ));
        assertThatNullPointerException()
            .isThrownBy(() -> new StorageSlotRecord(
                playerId,
                0,
                null,
                0,
                Capacity.unlimited()
            ));
        assertThatNullPointerException()
            .isThrownBy(() -> new StorageSlotRecord(
                playerId,
                0,
                Optional.empty(),
                0,
                null
            ));
        assertThatNullPointerException()
            .isThrownBy(() -> new StorageSlotRepository(null));
    }

    @Test
    void findSlotsReturnsEmptyListForPlayerWithNoRows() throws SQLException, IOException {
        DataSource dataSource = migratedDataSource("empty-slots.db");
        StorageSlotRepository repository = new StorageSlotRepository(dataSource);

        assertThat(repository.findSlots(UUID.randomUUID())).isEmpty();
    }

    @Test
    void findSlotsMapsEmptyLimitedAndUnlimitedRowsInSlotOrder() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        DataSource dataSource = migratedDataSource("ordered-slots.db");
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                INSERT INTO havenvault_storage_slots (
                    player_id,
                    slot_index,
                    capacity_limit,
                    unlimited_capacity
                )
                VALUES
                    ('%s', 2, NULL, TRUE),
                    ('%s', 0, 64, FALSE)
                """.formatted(playerId, playerId));
        }
        StorageSlotRepository repository = new StorageSlotRepository(dataSource);

        assertThat(repository.findSlots(playerId))
            .containsExactly(
                new StorageSlotRecord(
                    playerId,
                    0,
                    Optional.empty(),
                    0,
                    Capacity.limited(64)
                ),
                new StorageSlotRecord(
                    playerId,
                    2,
                    Optional.empty(),
                    0,
                    Capacity.unlimited()
                )
            );
    }

    @Test
    void findSlotsRejectsLimitedRowsWithoutCapacityLimit() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        DataSource dataSource = migratedDataSource("missing-limit.db");
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                INSERT INTO havenvault_storage_slots (
                    player_id,
                    slot_index,
                    capacity_limit,
                    unlimited_capacity
                )
                VALUES ('%s', 0, NULL, FALSE)
                """.formatted(playerId));
        }
        StorageSlotRepository repository = new StorageSlotRepository(dataSource);

        assertThatThrownBy(() -> repository.findSlots(playerId))
            .isInstanceOf(SQLException.class)
            .hasMessageContaining("capacity_limit");
    }

    private DataSource migratedDataSource(String fileName) throws SQLException, IOException {
        DataSource dataSource = new DriverManagerDataSource(sqliteUrl(fileName));
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(Files.readString(V2_MIGRATION));
        }
        return dataSource;
    }

    private String sqliteUrl(String fileName) {
        return "jdbc:sqlite:" + tempDir.resolve(fileName);
    }
}
