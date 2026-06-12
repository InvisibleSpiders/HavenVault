package dev.invisiblespiders.havenvault.plugin.persistence.bank;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record PurchasedUpgradeRecord(
    UUID playerId,
    String upgradeId,
    Instant purchasedAt
) {
    public PurchasedUpgradeRecord {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(upgradeId, "upgradeId");
        Objects.requireNonNull(purchasedAt, "purchasedAt");
    }
}
