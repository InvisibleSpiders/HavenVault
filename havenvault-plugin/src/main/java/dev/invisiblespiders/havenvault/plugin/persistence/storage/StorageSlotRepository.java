package dev.invisiblespiders.havenvault.plugin.persistence.storage;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import javax.sql.DataSource;

public final class StorageSlotRepository {
    private static final String COUNT_SLOTS_SQL = """
        SELECT COUNT(*)
        FROM havenvault_storage_slots
        WHERE player_id = ?
        """;
    private static final String COUNT_OCCUPIED_SLOTS_FROM_INDEX_SQL = """
        SELECT COUNT(*)
        FROM havenvault_storage_slots
        WHERE player_id = ?
          AND slot_index >= ?
          AND quantity > 0
        """;
    private static final String INSERT_EMPTY_SLOT_SQL = """
        INSERT INTO havenvault_storage_slots (
            player_id,
            slot_index,
            capacity_limit,
            unlimited_capacity,
            item_fingerprint,
            item_blob,
            quantity
        )
        VALUES (?, ?, NULL, TRUE, NULL, NULL, 0)
        """;
    private static final String DELETE_SLOTS_FROM_INDEX_SQL = """
        DELETE FROM havenvault_storage_slots
        WHERE player_id = ?
          AND slot_index >= ?
        """;
    private static final String UPDATE_SLOT_CAPACITY_SQL = """
        UPDATE havenvault_storage_slots
        SET capacity_limit = ?,
            unlimited_capacity = ?,
            updated_at = CURRENT_TIMESTAMP
        WHERE player_id = ?
          AND slot_index = ?
        """;
    private static final String FIND_SLOT_SQL = """
        SELECT player_id, slot_index, item_fingerprint, quantity,
               capacity_limit, unlimited_capacity, item_blob
        FROM havenvault_storage_slots
        WHERE player_id = ?
          AND slot_index = ?
        """;
    private static final String FIND_SLOT_BLOB_SQL = """
        SELECT item_blob
        FROM havenvault_storage_slots
        WHERE player_id = ?
          AND slot_index = ?
        """;
    private static final String DEPOSIT_SLOT_SQL = """
        UPDATE havenvault_storage_slots
        SET item_fingerprint = CASE WHEN item_fingerprint IS NULL THEN ? ELSE item_fingerprint END,
            item_blob = CASE WHEN item_blob IS NULL THEN ? ELSE item_blob END,
            quantity = quantity + ?,
            updated_at = CURRENT_TIMESTAMP
        WHERE player_id = ? AND slot_index = ?
        """;
    private static final String WITHDRAW_SLOT_SQL = """
        UPDATE havenvault_storage_slots
        SET item_fingerprint = CASE WHEN quantity - ? <= 0 THEN NULL ELSE item_fingerprint END,
            item_blob = CASE WHEN quantity - ? <= 0 THEN NULL ELSE item_blob END,
            quantity = CASE WHEN quantity - ? <= 0 THEN 0 ELSE quantity - ? END,
            updated_at = CURRENT_TIMESTAMP
        WHERE player_id = ? AND slot_index = ?
        """;
    private final DataSource dataSource;
    private final ConcurrentHashMap<UUID, PlayerMutationLock> mutationLocks = new ConcurrentHashMap<>();

    public StorageSlotRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    public List<StorageSlotRecord> findAllSlots() throws SQLException {
        List<StorageSlotRecord> slots = new ArrayList<>();

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                 SELECT player_id,
                        slot_index,
                        item_fingerprint,
                        quantity,
                        capacity_limit,
                        unlimited_capacity,
                        item_blob
                 FROM havenvault_storage_slots
                 ORDER BY player_id, slot_index
                 """);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                slots.add(mapSlot(resultSet));
            }
        }

        return List.copyOf(slots);
    }

    public List<StorageSlotRecord> findSlots(UUID playerId) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        List<StorageSlotRecord> slots = new ArrayList<>();

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                 SELECT player_id,
                        slot_index,
                        item_fingerprint,
                        quantity,
                        capacity_limit,
                        unlimited_capacity,
                        item_blob
                 FROM havenvault_storage_slots
                 WHERE player_id = ?
                 ORDER BY slot_index
                 """)) {
            statement.setString(1, playerId.toString());

            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    slots.add(mapSlot(resultSet));
                }
            }
        }

        return List.copyOf(slots);
    }

    public void setSlotCount(UUID playerId, int slotCount) throws SQLException {
        setSlotCount(playerId, slotCount, false);
    }

    public void setSlotCount(UUID playerId, int slotCount, boolean force) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        requireNonNegative(slotCount, "slotCount");

        withPlayerMutationLock(playerId, () -> inTransaction(connection -> {
            int current = countSlots(connection, playerId);
            if (slotCount < current) {
                deleteRemovableSlotsFromIndex(connection, playerId, slotCount, force);
            }
            insertEmptySlots(connection, playerId, current, slotCount);
        }));
    }

    public void addSlots(UUID playerId, int amount) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        requireNonNegative(amount, "amount");

        withPlayerMutationLock(playerId, () -> inTransaction(connection -> {
            int current = countSlots(connection, playerId);
            insertEmptySlots(connection, playerId, current, current + amount);
        }));
    }

    public void removeSlots(UUID playerId, int amount, boolean force) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        requireNonNegative(amount, "amount");

        withPlayerMutationLock(playerId, () -> inTransaction(connection -> {
            int current = countSlots(connection, playerId);
            deleteRemovableSlotsFromIndex(connection, playerId, Math.max(0, current - amount), force);
        }));
    }

    public void setSlotCapacity(UUID playerId, int slotIndex, Capacity capacity) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(capacity, "capacity");
        requireNonNegative(slotIndex, "slotIndex");

        withPlayerMutationLock(playerId, () -> inTransaction(connection -> {
            int updated = updateSlotCapacity(connection, playerId, slotIndex, capacity);
            if (updated == 0) {
                throw new StorageSlotNotFoundException(slotIndex);
            }
        }));
    }

    public Optional<StorageSlotRecord> findSlot(UUID playerId, int slotIndex) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        requireNonNegative(slotIndex, "slotIndex");
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(FIND_SLOT_SQL)) {
            statement.setString(1, playerId.toString());
            statement.setInt(2, slotIndex);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapSlot(resultSet)) : Optional.empty();
            }
        }
    }

    public long depositToSlot(UUID playerId, int slotIndex, String fingerprint, byte[] blob, long amount)
        throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(fingerprint, "fingerprint");
        Objects.requireNonNull(blob, "blob");
        requireNonNegative(slotIndex, "slotIndex");
        if (amount <= 0) throw new IllegalArgumentException("amount must be positive");
        long[] deposited = {0};
        withPlayerMutationLock(playerId, () -> inTransaction(connection -> {
            Optional<StorageSlotRecord> slot = findSlotInConnection(connection, playerId, slotIndex);
            if (slot.isEmpty()) throw new StorageSlotNotFoundException(slotIndex);
            StorageSlotRecord record = slot.get();
            if (record.itemFingerprint().isPresent()
                    && !record.itemFingerprint().get().equals(fingerprint)) {
                throw new FingerprintMismatchException(slotIndex);
            }
            long capacity = record.capacity().isUnlimited() ? Long.MAX_VALUE
                : record.capacity().limit().getAsLong();
            long available = capacity - record.quantity();
            long actual = Math.min(amount, available);
            if (actual <= 0) { deposited[0] = 0; return; }
            try (PreparedStatement statement = connection.prepareStatement(DEPOSIT_SLOT_SQL)) {
                statement.setString(1, fingerprint);
                statement.setBytes(2, blob);
                statement.setLong(3, actual);
                statement.setString(4, playerId.toString());
                statement.setInt(5, slotIndex);
                statement.executeUpdate();
            }
            deposited[0] = actual;
        }));
        return deposited[0];
    }

    public StorageWithdrawalResult withdrawFromSlot(UUID playerId, int slotIndex, long requestedAmount)
        throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        requireNonNegative(slotIndex, "slotIndex");
        if (requestedAmount <= 0) throw new IllegalArgumentException("requestedAmount must be positive");
        StorageWithdrawalResult[] result = {null};
        withPlayerMutationLock(playerId, () -> inTransaction(connection -> {
            Optional<StorageSlotRecord> slot = findSlotInConnection(connection, playerId, slotIndex);
            if (slot.isEmpty()) throw new StorageSlotNotFoundException(slotIndex);
            StorageSlotRecord record = slot.get();
            long actual = Math.min(requestedAmount, record.quantity());
            if (actual <= 0) { result[0] = new StorageWithdrawalResult(null, 0); return; }
            byte[] blob = findSlotBlobInConnection(connection, playerId, slotIndex);
            try (PreparedStatement statement = connection.prepareStatement(WITHDRAW_SLOT_SQL)) {
                statement.setLong(1, actual);
                statement.setLong(2, actual);
                statement.setLong(3, actual);
                statement.setLong(4, actual);
                statement.setString(5, playerId.toString());
                statement.setInt(6, slotIndex);
                statement.executeUpdate();
            }
            result[0] = new StorageWithdrawalResult(blob, actual);
        }));
        return result[0];
    }

    private Optional<StorageSlotRecord> findSlotInConnection(Connection connection, UUID playerId, int slotIndex)
        throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(FIND_SLOT_SQL)) {
            statement.setString(1, playerId.toString());
            statement.setInt(2, slotIndex);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapSlot(resultSet)) : Optional.empty();
            }
        }
    }

    private byte[] findSlotBlobInConnection(Connection connection, UUID playerId, int slotIndex)
        throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(FIND_SLOT_BLOB_SQL)) {
            statement.setString(1, playerId.toString());
            statement.setInt(2, slotIndex);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? resultSet.getBytes("item_blob") : null;
            }
        }
    }

    private static void requireNonNegative(int value, String name) {
        if (value < 0) {
            throw new IllegalArgumentException(name + " must be non-negative.");
        }
    }

    private static int countSlots(Connection connection, UUID playerId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(COUNT_SLOTS_SQL)) {
            statement.setString(1, playerId.toString());

            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return resultSet.getInt(1);
                }
            }
        }
        throw new SQLException("Storage slot count query returned no rows.");
    }

    private static int countOccupiedSlotsFromIndex(
        Connection connection,
        UUID playerId,
        int firstSlotIndex
    ) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(COUNT_OCCUPIED_SLOTS_FROM_INDEX_SQL)) {
            statement.setString(1, playerId.toString());
            statement.setInt(2, firstSlotIndex);

            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return resultSet.getInt(1);
                }
            }
        }
        throw new SQLException("Occupied storage slot count query returned no rows.");
    }

    private static void insertEmptySlots(
        Connection connection,
        UUID playerId,
        int firstSlotIndex,
        int exclusiveSlotCount
    ) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT_EMPTY_SLOT_SQL)) {
            for (int slotIndex = firstSlotIndex; slotIndex < exclusiveSlotCount; slotIndex++) {
                statement.setString(1, playerId.toString());
                statement.setInt(2, slotIndex);
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private static void deleteSlotsFromIndex(
        Connection connection,
        UUID playerId,
        int firstSlotIndex
    ) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(DELETE_SLOTS_FROM_INDEX_SQL)) {
            statement.setString(1, playerId.toString());
            statement.setInt(2, firstSlotIndex);
            statement.executeUpdate();
        }
    }

    private static void deleteRemovableSlotsFromIndex(
        Connection connection,
        UUID playerId,
        int firstSlotIndex,
        boolean force
    ) throws SQLException {
        if (!force && countOccupiedSlotsFromIndex(connection, playerId, firstSlotIndex) > 0) {
            throw new OccupiedStorageSlotsException();
        }
        deleteSlotsFromIndex(connection, playerId, firstSlotIndex);
    }

    private static int updateSlotCapacity(
        Connection connection,
        UUID playerId,
        int slotIndex,
        Capacity capacity
    ) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(UPDATE_SLOT_CAPACITY_SQL)) {
            OptionalLong limit = capacity.limit();
            if (limit.isPresent()) {
                statement.setLong(1, limit.getAsLong());
                statement.setBoolean(2, false);
            } else {
                statement.setNull(1, Types.BIGINT);
                statement.setBoolean(2, true);
            }
            statement.setString(3, playerId.toString());
            statement.setInt(4, slotIndex);
            return statement.executeUpdate();
        }
    }

    private void inTransaction(TransactionWork work) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            try {
                connection.setAutoCommit(false);
                work.execute(connection);
                connection.commit();
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            } finally {
                connection.setAutoCommit(originalAutoCommit);
            }
        }
    }

    private void withPlayerMutationLock(UUID playerId, PlayerMutationWork work) throws SQLException {
        PlayerMutationLock mutationLock = mutationLocks.compute(playerId, (ignored, existing) -> {
            PlayerMutationLock lock = existing == null ? new PlayerMutationLock() : existing;
            lock.retain();
            return lock;
        });

        mutationLock.lock();
        try {
            work.execute();
        } finally {
            mutationLock.unlock();
            mutationLocks.computeIfPresent(playerId, (ignored, existing) -> {
                if (existing != mutationLock) {
                    return existing;
                }
                return mutationLock.release() ? null : mutationLock;
            });
        }
    }

    private static void rollback(Connection connection, Exception exception) {
        try {
            connection.rollback();
        } catch (SQLException rollbackException) {
            exception.addSuppressed(rollbackException);
        }
    }

    private static StorageSlotRecord mapSlot(ResultSet resultSet) throws SQLException {
        return new StorageSlotRecord(
            UUID.fromString(resultSet.getString("player_id")),
            resultSet.getInt("slot_index"),
            Optional.ofNullable(resultSet.getString("item_fingerprint")),
            resultSet.getLong("quantity"),
            capacity(resultSet),
            Optional.ofNullable(resultSet.getBytes("item_blob"))
        );
    }

    private static Capacity capacity(ResultSet resultSet) throws SQLException {
        if (resultSet.getBoolean("unlimited_capacity")) {
            return Capacity.unlimited();
        }

        long limit = resultSet.getLong("capacity_limit");
        if (resultSet.wasNull()) {
            throw new SQLException("Limited storage slot row is missing capacity_limit.");
        }
        return Capacity.limited(limit);
    }

    @FunctionalInterface
    private interface TransactionWork {
        void execute(Connection connection) throws SQLException;
    }

    @FunctionalInterface
    private interface PlayerMutationWork {
        void execute() throws SQLException;
    }

    private static final class PlayerMutationLock {
        private final ReentrantLock lock = new ReentrantLock();
        private int references;

        private void retain() {
            references++;
        }

        private boolean release() {
            references--;
            return references == 0;
        }

        private void lock() {
            lock.lock();
        }

        private void unlock() {
            lock.unlock();
        }
    }
}
