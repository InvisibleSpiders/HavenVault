package dev.invisiblespiders.havenvault.api.model;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record StorageSlotView(
    UUID playerId,
    int slotIndex,
    Optional<String> itemFingerprint,
    long quantity,
    Capacity capacity,
    Optional<byte[]> itemBlob
) {
    public StorageSlotView {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(itemFingerprint, "itemFingerprint");
        Objects.requireNonNull(capacity, "capacity");
        Objects.requireNonNull(itemBlob, "itemBlob");
    }
}
