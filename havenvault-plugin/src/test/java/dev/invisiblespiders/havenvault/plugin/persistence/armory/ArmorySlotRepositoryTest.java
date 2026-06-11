package dev.invisiblespiders.havenvault.plugin.persistence.armory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ArmorySlotRepositoryTest {

    private static final Path V4_MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V4__armory_foundation.sql"
    );

    @TempDir
    private Path tempDir;

    @Test
    void newPlayerHasNoSlots() throws Exception {
        ArmorySlotRepository repo = new ArmorySlotRepository(migratedDataSource("no-slots.db"));

        assertThat(repo.findSlots(UUID.randomUUID())).isEmpty();
    }

    @Test
    void addSlotsCreatesEmptySlots() throws Exception {
        UUID playerId = UUID.randomUUID();
        ArmorySlotRepository repo = new ArmorySlotRepository(migratedDataSource("add-slots.db"));

        repo.addSlots(playerId, 3);
        List<ArmorySlotRecord> slots = repo.findSlots(playerId);

        assertThat(slots).hasSize(3);
        assertThat(slots).allMatch(s -> !s.occupied());
        assertThat(slots).allMatch(s -> s.name().isEmpty());
        assertThat(slots.stream().map(ArmorySlotRecord::slotIndex).toList())
            .containsExactly(0, 1, 2);
    }

    @Test
    void addSlotsIsIdempotentForExistingSlots() throws Exception {
        UUID playerId = UUID.randomUUID();
        ArmorySlotRepository repo = new ArmorySlotRepository(migratedDataSource("add-idempotent.db"));

        repo.addSlots(playerId, 3);
        repo.addSlots(playerId, 2);

        assertThat(repo.findSlots(playerId)).hasSize(5);
    }

    @Test
    void setSlotCountIncreasesSlots() throws Exception {
        UUID playerId = UUID.randomUUID();
        ArmorySlotRepository repo = new ArmorySlotRepository(migratedDataSource("set-count-up.db"));

        repo.setSlotCount(playerId, 5);

        assertThat(repo.findSlots(playerId)).hasSize(5);
    }

    @Test
    void setSlotCountDecreasesEmptySlots() throws Exception {
        UUID playerId = UUID.randomUUID();
        ArmorySlotRepository repo = new ArmorySlotRepository(migratedDataSource("set-count-down.db"));
        repo.addSlots(playerId, 5);

        repo.setSlotCount(playerId, 2);

        assertThat(repo.findSlots(playerId)).hasSize(2);
    }

    @Test
    void removeSlotsRemovesFromHighestIndex() throws Exception {
        UUID playerId = UUID.randomUUID();
        ArmorySlotRepository repo = new ArmorySlotRepository(migratedDataSource("remove-slots.db"));
        repo.addSlots(playerId, 4);

        repo.removeSlots(playerId, 2, false);

        List<ArmorySlotRecord> remaining = repo.findSlots(playerId);
        assertThat(remaining).hasSize(2);
        assertThat(remaining.stream().map(ArmorySlotRecord::slotIndex).toList())
            .containsExactly(0, 1);
    }

    @Test
    void removeSlotsThrowsWhenOccupiedAndNotForced() throws Exception {
        UUID playerId = UUID.randomUUID();
        ArmorySlotRepository repo = new ArmorySlotRepository(migratedDataSource("remove-occupied.db"));
        repo.addSlots(playerId, 3);
        repo.saveItems(playerId, 2, new byte[]{1, 2, 3}); // slot 2 occupied

        assertThatThrownBy(() -> repo.removeSlots(playerId, 1, false))
            .isInstanceOf(OccupiedArmorySlotException.class);
    }

    @Test
    void removeSlotsForceDeletesOccupiedSlot() throws Exception {
        UUID playerId = UUID.randomUUID();
        ArmorySlotRepository repo = new ArmorySlotRepository(migratedDataSource("force-remove.db"));
        repo.addSlots(playerId, 3);
        repo.saveItems(playerId, 2, new byte[]{1, 2, 3});

        repo.removeSlots(playerId, 1, true);

        assertThat(repo.findSlots(playerId)).hasSize(2);
    }

    @Test
    void renameSlotUpdatesName() throws Exception {
        UUID playerId = UUID.randomUUID();
        ArmorySlotRepository repo = new ArmorySlotRepository(migratedDataSource("rename.db"));
        repo.addSlots(playerId, 2);

        ArmorySlotRecord result = repo.renameSlot(playerId, 1, "PvP Kit");

        assertThat(result.name()).isEqualTo("PvP Kit");
        assertThat(result.slotIndex()).isEqualTo(1);
    }

    @Test
    void renameSlotThrowsForMissingSlot() throws Exception {
        UUID playerId = UUID.randomUUID();
        ArmorySlotRepository repo = new ArmorySlotRepository(migratedDataSource("rename-missing.db"));

        assertThatThrownBy(() -> repo.renameSlot(playerId, 0, "Test"))
            .isInstanceOf(ArmorySlotNotFoundException.class);
    }

    @Test
    void saveAndClearItemsTogglesOccupied() throws Exception {
        UUID playerId = UUID.randomUUID();
        ArmorySlotRepository repo = new ArmorySlotRepository(migratedDataSource("save-clear.db"));
        repo.addSlots(playerId, 1);

        assertThat(repo.findSlot(playerId, 0)).hasValueSatisfying(s -> assertThat(s.occupied()).isFalse());

        repo.saveItems(playerId, 0, new byte[]{10, 20, 30});
        assertThat(repo.findSlot(playerId, 0)).hasValueSatisfying(s -> {
            assertThat(s.occupied()).isTrue();
            assertThat(s.itemsBlob()).hasValueSatisfying(b -> assertThat(b).containsExactly(10, 20, 30));
        });

        repo.clearItems(playerId, 0);
        assertThat(repo.findSlot(playerId, 0)).hasValueSatisfying(s -> assertThat(s.occupied()).isFalse());
    }

    @Test
    void findAllSlotsReturnsAllPlayers() throws Exception {
        UUID player1 = UUID.randomUUID();
        UUID player2 = UUID.randomUUID();
        ArmorySlotRepository repo = new ArmorySlotRepository(migratedDataSource("find-all.db"));
        repo.addSlots(player1, 2);
        repo.addSlots(player2, 3);

        assertThat(repo.findAllSlots()).hasSize(5);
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
