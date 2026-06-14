package dev.invisiblespiders.havenvault.plugin.service;

import static org.assertj.core.api.Assertions.assertThat;

import dev.invisiblespiders.havenvault.api.model.ArmorySetView;
import dev.invisiblespiders.havenvault.plugin.persistence.armory.ArmorySlotRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ArmoryServiceImplTest {

    private static final Path V4_MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V4__armory_foundation.sql"
    );

    @TempDir
    private Path tempDir;

    @Test
    void createsDefaultSlotsForNewPlayers() throws Exception {
        UUID playerId = UUID.randomUUID();
        ArmorySlotRepository repository =
            new ArmorySlotRepository(migratedDataSource("default-slots.db"));
        ArmoryServiceImpl service = new ArmoryServiceImpl(repository, 1);

        List<ArmorySetView> sets = service.sets(playerId);

        assertThat(sets).hasSize(1);
        assertThat(sets.getFirst().slotIndex()).isZero();
        assertThat(repository.findSlots(playerId)).hasSize(1);
    }

    private DataSource migratedDataSource(String fileName) throws Exception {
        DataSource ds = new DriverManagerDataSource(
            "jdbc:sqlite:" + tempDir.resolve(fileName));
        try (Connection c = ds.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate(Files.readString(V4_MIGRATION));
        }
        return ds;
    }
}
