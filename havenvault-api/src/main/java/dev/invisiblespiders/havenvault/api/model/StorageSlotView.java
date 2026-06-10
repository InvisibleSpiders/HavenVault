package dev.invisiblespiders.havenvault.api.model;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record StorageSlotView(
    UUID playerId,
    int slotIndex,
    Optional<String> itemFingerprint,
    long quantity,
    Capacity capacity
) {
    public StorageSlotView {
        Objects.requireNonNull(playerId, "playerId");
        itemFingerprint = itemFingerprint == null ? Optional.empty() : itemFingerprint;
        Objects.requireNonNull(capacity, "capacity");
    }
}
