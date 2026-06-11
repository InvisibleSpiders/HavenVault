package dev.invisiblespiders.havenvault.plugin.service;

import static org.assertj.core.api.Assertions.assertThat;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import dev.invisiblespiders.havenvault.api.model.StorageSlotView;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StorageServiceImplTest {
    private static final UUID PLAYER_ID =
        UUID.fromString("00000000-0000-0000-0000-000000000456");
    private static final Path STORAGE_MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V2__storage_foundation.sql"
    );

    @TempDir
    private Path tempDir;

    private DataSource dataSource;
    private StorageServiceImpl service;

    @BeforeEach
    void setUp() throws Exception {
        dataSource = new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve("service.db"));
        applyStorageSchema(dataSource);
        service = new StorageServiceImpl(new StorageSlotRepository(dataSource));
    }

    @Test
    void setSlotCountCreatesReadableStorageSlotViews() {
        VaultResult<Void> result = service.setSlotCount(PLAYER_ID, 2);

        assertThat(result.succeeded()).isTrue();
        List<StorageSlotView> slots = service.slots(PLAYER_ID);
        assertThat(slots).extracting(StorageSlotView::slotIndex).containsExactly(0, 1);
        assertThat(slots).allSatisfy(slot -> {
            assertThat(slot.playerId()).isEqualTo(PLAYER_ID);
            assertThat(slot.itemFingerprint()).isEmpty();
            assertThat(slot.quantity()).isZero();
            assertThat(slot.capacity()).isEqualTo(Capacity.unlimited());
        });
    }

    @Test
    void setSlotCapacityMissingSlotMapsToNoSlot() {
        VaultResult<Void> result = service.setSlotCapacity(PLAYER_ID, 99, Capacity.limited(10));

        assertThat(result.succeeded()).isFalse();
        assertThat(result.failure()).contains(VaultFailure.NO_SLOT);
        assertThat(result.message()).contains("Storage slot 99 does not exist");
    }

    @Test
    void nonForcedRemoveOccupiedSlotMapsToSlotOccupied() throws Exception {
        service.setSlotCount(PLAYER_ID, 2);
        occupySlot(PLAYER_ID, 1);

        VaultResult<Void> result = service.removeSlots(PLAYER_ID, 1, false);

        assertThat(result.succeeded()).isFalse();
        assertThat(result.failure()).contains(VaultFailure.SLOT_OCCUPIED);
        assertThat(service.slots(PLAYER_ID))
            .extracting(StorageSlotView::slotIndex)
            .containsExactly(0, 1);
    }

    @Test
    void forcedRemoveDeletesOccupiedSlot() throws Exception {
        service.setSlotCount(PLAYER_ID, 2);
        occupySlot(PLAYER_ID, 1);

        VaultResult<Void> result = service.removeSlots(PLAYER_ID, 1, true);

        assertThat(result.succeeded()).isTrue();
        assertThat(service.slots(PLAYER_ID))
            .extracting(StorageSlotView::slotIndex)
            .containsExactly(0);
    }

    @Test
    void depositNullItemReturnInvalidItem() {
        service.setSlotCount(PLAYER_ID, 1);

        VaultResult<Long> result = service.deposit(PLAYER_ID, 0, null);

        assertThat(result.succeeded()).isFalse();
        assertThat(result.failure()).contains(VaultFailure.INVALID_ITEM);
    }

    @Test
    void withdrawFromEmptySlotReturnsSlotFull() {
        service.setSlotCount(PLAYER_ID, 1);

        VaultResult<org.bukkit.inventory.ItemStack> result = service.withdraw(PLAYER_ID, 0, 1);

        assertThat(result.succeeded()).isFalse();
        assertThat(result.failure()).contains(VaultFailure.SLOT_FULL);
    }

    @Test
    void withdrawFromMissingSlotReturnsNoSlot() {
        VaultResult<org.bukkit.inventory.ItemStack> result = service.withdraw(PLAYER_ID, 99, 1);

        assertThat(result.succeeded()).isFalse();
        assertThat(result.failure()).contains(VaultFailure.NO_SLOT);
    }


    private static void applyStorageSchema(DataSource dataSource) throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(Files.readString(STORAGE_MIGRATION));
        }
    }

    private void occupySlot(UUID playerId, int slotIndex) throws Exception {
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
            statement.setBytes(2, new byte[] {1});
            statement.setLong(3, 1);
            statement.setString(4, playerId.toString());
            statement.setInt(5, slotIndex);
            statement.executeUpdate();
        }
    }
}
