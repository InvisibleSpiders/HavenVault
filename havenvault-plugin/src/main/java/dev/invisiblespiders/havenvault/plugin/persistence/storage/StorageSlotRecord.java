package dev.invisiblespiders.havenvault.plugin.persistence.storage;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record StorageSlotRecord(
    UUID playerId,
    int slotIndex,
    Optional<String> itemFingerprint,
    long quantity,
    Capacity capacity,
    Optional<byte[]> itemBlob
) {
    public StorageSlotRecord {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(itemFingerprint, "itemFingerprint");
        Objects.requireNonNull(capacity, "capacity");
        Objects.requireNonNull(itemBlob, "itemBlob");
    }
}
