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
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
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
                Capacity.unlimited(),
                Optional.empty()
            ));
        assertThatNullPointerException()
            .isThrownBy(() -> new StorageSlotRecord(
                playerId,
                0,
                null,
                0,
                Capacity.unlimited(),
                Optional.empty()
            ));
        assertThatNullPointerException()
            .isThrownBy(() -> new StorageSlotRecord(
                playerId,
                0,
                Optional.empty(),
                0,
                null,
                Optional.empty()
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
                    Capacity.limited(64),
                    Optional.empty()
                ),
                new StorageSlotRecord(
                    playerId,
                    2,
                    Optional.empty(),
                    0,
                    Capacity.unlimited(),
                    Optional.empty()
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

    @Test
    void setSlotCountCreatesSequentialEmptySlots() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        StorageSlotRepository repository = new StorageSlotRepository(
            migratedDataSource("set-slot-count.db")
        );

        repository.setSlotCount(playerId, 3);

        assertThat(repository.findSlots(playerId))
            .containsExactly(
                emptySlot(playerId, 0),
                emptySlot(playerId, 1),
                emptySlot(playerId, 2)
            );
    }

    @Test
    void addSlotsAppendsAfterExistingSlots() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        StorageSlotRepository repository = new StorageSlotRepository(
            migratedDataSource("add-slots.db")
        );

        repository.setSlotCount(playerId, 2);
        repository.addSlots(playerId, 2);

        assertThat(repository.findSlots(playerId))
            .containsExactly(
                emptySlot(playerId, 0),
                emptySlot(playerId, 1),
                emptySlot(playerId, 2),
                emptySlot(playerId, 3)
            );
    }

    @Test
    void concurrentAddSlotsForSamePlayerGrantsEverySlot() throws Exception {
        int grants = 24;
        UUID playerId = UUID.randomUUID();
        StorageSlotRepository repository = new StorageSlotRepository(
            migratedDataSource("concurrent-add-slots.db")
        );
        repository.setSlotCount(playerId, 0);
        ExecutorService executor = Executors.newFixedThreadPool(grants);
        CountDownLatch ready = new CountDownLatch(grants);
        CountDownLatch start = new CountDownLatch(1);

        try {
            List<CompletableFuture<Void>> futures = IntStream.range(0, grants)
                .mapToObj(ignored -> CompletableFuture.runAsync(() -> {
                    ready.countDown();
                    await(start);
                    try {
                        repository.addSlots(playerId, 1);
                    } catch (SQLException exception) {
                        throw new CompletionException(exception);
                    }
                }, executor))
                .toList();

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new))
                .get(10, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(repository.findSlots(playerId))
            .extracting(StorageSlotRecord::slotIndex)
            .containsExactlyElementsOf(IntStream.range(0, grants).boxed().toList());
    }

    @Test
    void forcedRemoveSlotsDeletesHighestSlots() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        StorageSlotRepository repository = new StorageSlotRepository(
            migratedDataSource("remove-slots.db")
        );

        repository.setSlotCount(playerId, 4);
        repository.removeSlots(playerId, 2, true);

        assertThat(repository.findSlots(playerId))
            .containsExactly(
                emptySlot(playerId, 0),
                emptySlot(playerId, 1)
            );
    }

    @Test
    void setSlotCountRejectsShrinkingOccupiedSlotsWithoutForce() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        DataSource dataSource = migratedDataSource("set-slot-count-occupied-removal.db");
        StorageSlotRepository repository = new StorageSlotRepository(
            dataSource
        );
        repository.setSlotCount(playerId, 3);
        markSlotOccupied(dataSource, playerId, 2);

        assertThatThrownBy(() -> repository.setSlotCount(playerId, 1))
            .isInstanceOf(OccupiedStorageSlotsException.class)
            .hasMessage("Cannot remove storage slots that still contain items.");
        assertThat(repository.findSlots(playerId))
            .containsExactly(
                emptySlot(playerId, 0),
                emptySlot(playerId, 1),
                occupiedSlot(playerId, 2)
            );
    }

    @Test
    void forcedSetSlotCountDeletesOccupiedSlots() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        DataSource dataSource = migratedDataSource("forced-set-slot-count-removal.db");
        StorageSlotRepository repository = new StorageSlotRepository(
            dataSource
        );
        repository.setSlotCount(playerId, 3);
        markSlotOccupied(dataSource, playerId, 2);

        repository.setSlotCount(playerId, 1, true);

        assertThat(repository.findSlots(playerId))
            .containsExactly(
                emptySlot(playerId, 0)
            );
    }

    @Test
    void removeSlotsRejectsOccupiedSlotsWithoutForce() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        DataSource dataSource = migratedDataSource("non-forced-remove-occupied-slots.db");
        StorageSlotRepository repository = new StorageSlotRepository(
            dataSource
        );
        repository.setSlotCount(playerId, 4);
        markSlotOccupied(dataSource, playerId, 3);

        assertThatThrownBy(() -> repository.removeSlots(playerId, 2, false))
            .isInstanceOf(OccupiedStorageSlotsException.class)
            .hasMessage("Cannot remove storage slots that still contain items.");
        assertThat(repository.findSlots(playerId))
            .containsExactly(
                emptySlot(playerId, 0),
                emptySlot(playerId, 1),
                emptySlot(playerId, 2),
                occupiedSlot(playerId, 3)
            );
    }

    @Test
    void removeSlotsWithoutForceDeletesOnlyEmptySlots() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        StorageSlotRepository repository = new StorageSlotRepository(
            migratedDataSource("non-forced-remove-empty-slots.db")
        );
        repository.setSlotCount(playerId, 4);

        repository.removeSlots(playerId, 2, false);

        assertThat(repository.findSlots(playerId))
            .containsExactly(
                emptySlot(playerId, 0),
                emptySlot(playerId, 1)
            );
    }

    @Test
    void setSlotCapacityUpdatesLimitedCapacity() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        StorageSlotRepository repository = new StorageSlotRepository(
            migratedDataSource("limited-slot-capacity.db")
        );
        repository.setSlotCount(playerId, 1);

        repository.setSlotCapacity(playerId, 0, Capacity.limited(128));

        assertThat(repository.findSlots(playerId))
            .containsExactly(slotWithCapacity(playerId, 0, Capacity.limited(128)));
    }

    @Test
    void setSlotCapacityUpdatesUnlimitedCapacity() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        StorageSlotRepository repository = new StorageSlotRepository(
            migratedDataSource("unlimited-slot-capacity.db")
        );
        repository.setSlotCount(playerId, 1);
        repository.setSlotCapacity(playerId, 0, Capacity.limited(64));

        repository.setSlotCapacity(playerId, 0, Capacity.unlimited());

        assertThat(repository.findSlots(playerId))
            .containsExactly(slotWithCapacity(playerId, 0, Capacity.unlimited()));
    }

    @Test
    void setSlotCapacityRejectsMissingSlot() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        StorageSlotRepository repository = new StorageSlotRepository(
            migratedDataSource("missing-slot-capacity.db")
        );

        assertThatThrownBy(() -> repository.setSlotCapacity(playerId, 0, Capacity.limited(128)))
            .isInstanceOf(StorageSlotNotFoundException.class)
            .hasMessage("Storage slot 0 does not exist.");
    }

    @Test
    void slotCountMutationsRejectNegativeCounts() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        StorageSlotRepository repository = new StorageSlotRepository(
            migratedDataSource("negative-slot-counts.db")
        );

        assertThatThrownBy(() -> repository.setSlotCount(playerId, -1))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("slotCount");
        assertThatThrownBy(() -> repository.addSlots(playerId, -1))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("amount");
        assertThatThrownBy(() -> repository.removeSlots(playerId, -1, true))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("amount");
        assertThatThrownBy(() -> repository.setSlotCapacity(playerId, -1, Capacity.unlimited()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("slotIndex");
    }

    @Test
    void depositToSlotStoresFingerprintAndQuantity() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        StorageSlotRepository repository = new StorageSlotRepository(
            migratedDataSource("deposit-basic.db")
        );
        repository.setSlotCount(playerId, 1);

        long deposited = repository.depositToSlot(playerId, 0, "fp-abc", new byte[]{1, 2, 3}, 10);

        assertThat(deposited).isEqualTo(10);
        assertThat(repository.findSlot(playerId, 0))
            .hasValueSatisfying(slot -> {
                assertThat(slot.itemFingerprint()).contains("fp-abc");
                assertThat(slot.quantity()).isEqualTo(10);
            });
    }

    @Test
    void depositToSlotCapacityLimitCapsDeposit() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        StorageSlotRepository repository = new StorageSlotRepository(
            migratedDataSource("deposit-cap.db")
        );
        repository.setSlotCount(playerId, 1);
        repository.setSlotCapacity(playerId, 0, Capacity.limited(5));

        long deposited = repository.depositToSlot(playerId, 0, "fp-abc", new byte[]{1}, 10);

        assertThat(deposited).isEqualTo(5);
        assertThat(repository.findSlot(playerId, 0))
            .hasValueSatisfying(slot -> assertThat(slot.quantity()).isEqualTo(5));
    }

    @Test
    void depositToSlotFingerprintMismatchThrows() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        StorageSlotRepository repository = new StorageSlotRepository(
            migratedDataSource("deposit-mismatch.db")
        );
        repository.setSlotCount(playerId, 1);
        repository.depositToSlot(playerId, 0, "fp-original", new byte[]{1}, 1);

        assertThatThrownBy(() -> repository.depositToSlot(playerId, 0, "fp-different", new byte[]{2}, 1))
            .isInstanceOf(FingerprintMismatchException.class);
    }

    @Test
    void depositToSlotMissingSlotThrows() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        StorageSlotRepository repository = new StorageSlotRepository(
            migratedDataSource("deposit-missing.db")
        );

        assertThatThrownBy(() -> repository.depositToSlot(playerId, 0, "fp", new byte[]{1}, 1))
            .isInstanceOf(StorageSlotNotFoundException.class);
    }

    @Test
    void withdrawFromSlotDecrementsQuantityAndReturnsBlob() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        StorageSlotRepository repository = new StorageSlotRepository(
            migratedDataSource("withdraw-basic.db")
        );
        repository.setSlotCount(playerId, 1);
        repository.depositToSlot(playerId, 0, "fp-xyz", new byte[]{9, 8, 7}, 10);

        StorageWithdrawalResult result = repository.withdrawFromSlot(playerId, 0, 4);

        assertThat(result.actual()).isEqualTo(4);
        assertThat(result.blob()).containsExactly(9, 8, 7);
        assertThat(repository.findSlot(playerId, 0))
            .hasValueSatisfying(slot -> assertThat(slot.quantity()).isEqualTo(6));
    }

    @Test
    void withdrawFromSlotClearsFingerprintWhenFullyDrained() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        StorageSlotRepository repository = new StorageSlotRepository(
            migratedDataSource("withdraw-drain.db")
        );
        repository.setSlotCount(playerId, 1);
        repository.depositToSlot(playerId, 0, "fp-xyz", new byte[]{1}, 3);

        repository.withdrawFromSlot(playerId, 0, 3);

        assertThat(repository.findSlot(playerId, 0))
            .hasValueSatisfying(slot -> {
                assertThat(slot.itemFingerprint()).isEmpty();
                assertThat(slot.quantity()).isZero();
            });
    }

    @Test
    void withdrawFromEmptySlotReturnsZeroActual() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        StorageSlotRepository repository = new StorageSlotRepository(
            migratedDataSource("withdraw-empty.db")
        );
        repository.setSlotCount(playerId, 1);

        StorageWithdrawalResult result = repository.withdrawFromSlot(playerId, 0, 5);

        assertThat(result.actual()).isZero();
        assertThat(result.blob()).isNull();
    }

    @Test
    void withdrawFromMissingSlotThrows() throws SQLException, IOException {
        UUID playerId = UUID.randomUUID();
        StorageSlotRepository repository = new StorageSlotRepository(
            migratedDataSource("withdraw-missing.db")
        );

        assertThatThrownBy(() -> repository.withdrawFromSlot(playerId, 0, 1))
            .isInstanceOf(StorageSlotNotFoundException.class);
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

    private static void markSlotOccupied(
        DataSource dataSource,
        UUID playerId,
        int slotIndex
    ) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                 UPDATE havenvault_storage_slots
                 SET item_fingerprint = ?,
                     quantity = 1
                 WHERE player_id = ?
                   AND slot_index = ?
                 """)) {
            statement.setString(1, "occupied");
            statement.setString(2, playerId.toString());
            statement.setInt(3, slotIndex);
            statement.executeUpdate();
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new CompletionException(exception);
        }
    }

    private static StorageSlotRecord emptySlot(UUID playerId, int slotIndex) {
        return new StorageSlotRecord(
            playerId,
            slotIndex,
            Optional.empty(),
            0,
            Capacity.unlimited(),
            Optional.empty()
        );
    }

    private static StorageSlotRecord occupiedSlot(UUID playerId, int slotIndex) {
        return new StorageSlotRecord(
            playerId,
            slotIndex,
            Optional.of("occupied"),
            1,
            Capacity.unlimited(),
            Optional.empty()
        );
    }

    private static StorageSlotRecord slotWithCapacity(
        UUID playerId,
        int slotIndex,
        Capacity capacity
    ) {
        return new StorageSlotRecord(
            playerId,
            slotIndex,
            Optional.empty(),
            0,
            capacity,
            Optional.empty()
        );
    }
}
