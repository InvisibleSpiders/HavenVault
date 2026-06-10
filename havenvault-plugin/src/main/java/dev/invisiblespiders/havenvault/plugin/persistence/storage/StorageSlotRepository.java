package dev.invisiblespiders.havenvault.plugin.persistence.storage;

import dev.invisiblespiders.havenvault.api.model.Capacity;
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

public final class StorageSlotRepository {
    private final DataSource dataSource;

    public StorageSlotRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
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
                        unlimited_capacity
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

    private static StorageSlotRecord mapSlot(ResultSet resultSet) throws SQLException {
        return new StorageSlotRecord(
            UUID.fromString(resultSet.getString("player_id")),
            resultSet.getInt("slot_index"),
            Optional.ofNullable(resultSet.getString("item_fingerprint")),
            resultSet.getLong("quantity"),
            capacity(resultSet)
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
}
