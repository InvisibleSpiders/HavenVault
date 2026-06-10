package dev.invisiblespiders.havenvault.api.model;

import java.util.Objects;
import java.util.UUID;

public record ArmorySetView(
    UUID playerId,
    int slotIndex,
    String name,
    boolean occupied
) {
    public ArmorySetView {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(name, "name");
    }
}
