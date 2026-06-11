package dev.invisiblespiders.havenvault.plugin.persistence.armory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;

public final class ArmorySlotRepository {

    private static final String COUNT_SLOTS_SQL = """
        SELECT COUNT(*)
        FROM havenvault_armory_sets
        WHERE player_id = ?
        """;

    private static final String COUNT_OCCUPIED_SLOTS_FROM_INDEX_SQL = """
        SELECT COUNT(*)
        FROM havenvault_armory_sets
        WHERE player_id = ?
          AND slot_index >= ?
          AND items_blob IS NOT NULL
        """;

    private static final String INSERT_EMPTY_SLOT_SQL = """
        INSERT INTO havenvault_armory_sets (player_id, slot_index, name)
        VALUES (?, ?, '')
        """;

    private static final String DELETE_SLOTS_FROM_INDEX_SQL = """
        DELETE FROM havenvault_armory_sets
        WHERE player_id = ?
          AND slot_index >= ?
        """;

    private static final String FIND_SLOTS_SQL = """
        SELECT player_id, slot_index, name, items_blob
        FROM havenvault_armory_sets
        WHERE player_id = ?
        ORDER BY slot_index
        """;

    private static final String FIND_SLOT_SQL = """
        SELECT player_id, slot_index, name, items_blob
        FROM havenvault_armory_sets
        WHERE player_id = ?
          AND slot_index = ?
        """;

    private static final String FIND_ALL_SLOTS_SQL = """
        SELECT player_id, slot_index, name, items_blob
        FROM havenvault_armory_sets
        ORDER BY player_id, slot_index
        """;

    private static final String UPDATE_NAME_SQL = """
        UPDATE havenvault_armory_sets
        SET name       = ?,
            updated_at = CURRENT_TIMESTAMP
        WHERE player_id  = ?
          AND slot_index = ?
        """;

    private static final String UPDATE_ITEMS_BLOB_SQL = """
        UPDATE havenvault_armory_sets
        SET items_blob = ?,
            updated_at = CURRENT_TIMESTAMP
        WHERE player_id  = ?
          AND slot_index = ?
        """;

    private final DataSource dataSource;

    public ArmorySlotRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    public List<ArmorySlotRecord> findSlots(UUID playerId) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        List<ArmorySlotRecord> slots = new ArrayList<>();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_SLOTS_SQL)) {
            ps.setString(1, playerId.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) slots.add(mapSlot(rs));
            }
        }
        return List.copyOf(slots);
    }

    public Optional<ArmorySlotRecord> findSlot(UUID playerId, int slotIndex) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_SLOT_SQL)) {
            ps.setString(1, playerId.toString());
            ps.setInt(2, slotIndex);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapSlot(rs)) : Optional.empty();
            }
        }
    }

    public List<ArmorySlotRecord> findAllSlots() throws SQLException {
        List<ArmorySlotRecord> slots = new ArrayList<>();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_ALL_SLOTS_SQL);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) slots.add(mapSlot(rs));
        }
        return List.copyOf(slots);
    }

    public void setSlotCount(UUID playerId, int slotCount) throws SQLException {
        setSlotCount(playerId, slotCount, false);
    }

    public void setSlotCount(UUID playerId, int slotCount, boolean force) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        requireNonNegative(slotCount, "slotCount");
        inTransaction(conn -> {
            int current = countSlots(conn, playerId);
            if (slotCount < current) {
                deleteRemovableSlotsFromIndex(conn, playerId, slotCount, force);
            }
            insertEmptySlots(conn, playerId, current, slotCount);
        });
    }

    public void addSlots(UUID playerId, int amount) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        requireNonNegative(amount, "amount");
        inTransaction(conn -> {
            int current = countSlots(conn, playerId);
            insertEmptySlots(conn, playerId, current, current + amount);
        });
    }

    public void removeSlots(UUID playerId, int amount, boolean force) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        requireNonNegative(amount, "amount");
        inTransaction(conn -> {
            int current = countSlots(conn, playerId);
            deleteRemovableSlotsFromIndex(conn, playerId, Math.max(0, current - amount), force);
        });
    }

    public ArmorySlotRecord renameSlot(UUID playerId, int slotIndex, String name) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(name, "name");
        requireNonNegative(slotIndex, "slotIndex");
        ArmorySlotRecord[] result = {null};
        inTransaction(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(UPDATE_NAME_SQL)) {
                ps.setString(1, name);
                ps.setString(2, playerId.toString());
                ps.setInt(3, slotIndex);
                if (ps.executeUpdate() == 0) throw new ArmorySlotNotFoundException(slotIndex);
            }
            result[0] = findSlotInConnection(conn, playerId, slotIndex)
                .orElseThrow(() -> new ArmorySlotNotFoundException(slotIndex));
        });
        return result[0];
    }

    public ArmorySlotRecord saveItems(UUID playerId, int slotIndex, byte[] itemsBlob)
            throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(itemsBlob, "itemsBlob");
        requireNonNegative(slotIndex, "slotIndex");
        ArmorySlotRecord[] result = {null};
        inTransaction(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(UPDATE_ITEMS_BLOB_SQL)) {
                ps.setBytes(1, itemsBlob);
                ps.setString(2, playerId.toString());
                ps.setInt(3, slotIndex);
                if (ps.executeUpdate() == 0) throw new ArmorySlotNotFoundException(slotIndex);
            }
            result[0] = findSlotInConnection(conn, playerId, slotIndex)
                .orElseThrow(() -> new ArmorySlotNotFoundException(slotIndex));
        });
        return result[0];
    }

    public ArmorySlotRecord clearItems(UUID playerId, int slotIndex) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        requireNonNegative(slotIndex, "slotIndex");
        ArmorySlotRecord[] result = {null};
        inTransaction(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(UPDATE_ITEMS_BLOB_SQL)) {
                ps.setNull(1, java.sql.Types.BLOB);
                ps.setString(2, playerId.toString());
                ps.setInt(3, slotIndex);
                if (ps.executeUpdate() == 0) throw new ArmorySlotNotFoundException(slotIndex);
            }
            result[0] = findSlotInConnection(conn, playerId, slotIndex)
                .orElseThrow(() -> new ArmorySlotNotFoundException(slotIndex));
        });
        return result[0];
    }

    private Optional<ArmorySlotRecord> findSlotInConnection(Connection conn, UUID playerId, int slotIndex)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(FIND_SLOT_SQL)) {
            ps.setString(1, playerId.toString());
            ps.setInt(2, slotIndex);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapSlot(rs)) : Optional.empty();
            }
        }
    }

    private static int countSlots(Connection conn, UUID playerId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(COUNT_SLOTS_SQL)) {
            ps.setString(1, playerId.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        }
        throw new SQLException("Armory slot count query returned no rows.");
    }

    private static void insertEmptySlots(Connection conn, UUID playerId, int from, int to)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(INSERT_EMPTY_SLOT_SQL)) {
            for (int i = from; i < to; i++) {
                ps.setString(1, playerId.toString());
                ps.setInt(2, i);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void deleteRemovableSlotsFromIndex(
        Connection conn, UUID playerId, int fromIndex, boolean force
    ) throws SQLException {
        if (!force) {
            try (PreparedStatement ps = conn.prepareStatement(COUNT_OCCUPIED_SLOTS_FROM_INDEX_SQL)) {
                ps.setString(1, playerId.toString());
                ps.setInt(2, fromIndex);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next() && rs.getInt(1) > 0) throw new OccupiedArmorySlotException();
                }
            }
        }
        try (PreparedStatement ps = conn.prepareStatement(DELETE_SLOTS_FROM_INDEX_SQL)) {
            ps.setString(1, playerId.toString());
            ps.setInt(2, fromIndex);
            ps.executeUpdate();
        }
    }

    private void inTransaction(TransactionWork work) throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            boolean original = conn.getAutoCommit();
            try {
                conn.setAutoCommit(false);
                work.execute(conn);
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                try { conn.rollback(); } catch (SQLException re) { e.addSuppressed(re); }
                throw e;
            } finally {
                conn.setAutoCommit(original);
            }
        }
    }

    private static ArmorySlotRecord mapSlot(ResultSet rs) throws SQLException {
        byte[] blob = rs.getBytes("items_blob");
        return new ArmorySlotRecord(
            UUID.fromString(rs.getString("player_id")),
            rs.getInt("slot_index"),
            rs.getString("name"),
            Optional.ofNullable(blob)
        );
    }

    private static void requireNonNegative(int value, String name) {
        if (value < 0) throw new IllegalArgumentException(name + " must be non-negative");
    }

    @FunctionalInterface
    private interface TransactionWork {
        void execute(Connection connection) throws SQLException;
    }
}
