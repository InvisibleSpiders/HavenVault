package dev.invisiblespiders.havenvault.plugin.persistence.armory;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record ArmorySlotRecord(
    UUID playerId,
    int slotIndex,
    String name,
    Optional<byte[]> itemsBlob
) {
    public ArmorySlotRecord {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(itemsBlob, "itemsBlob");
    }

    public boolean occupied() {
        return itemsBlob.isPresent();
    }
}
