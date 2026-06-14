package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import java.util.UUID;

public final class ArmorySlotsEffect implements UpgradeEffect {

    private final int count;
    private final int maxSlots;

    public ArmorySlotsEffect(int count, int maxSlots) {
        if (count < 1) throw new IllegalArgumentException("count must be >= 1");
        if (maxSlots < 1) throw new IllegalArgumentException("maxSlots must be >= 1");
        this.count = count;
        this.maxSlots = maxSlots;
    }

    @Override
    public VaultResult<Void> validate(UUID playerId, UpgradeContext context) {
        if (context.armoryService() == null) {
            return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Armory service is unavailable.");
        }
        int current = context.armoryService().sets(playerId).size();
        if (current + count > maxSlots) {
            return VaultResult.failure(VaultFailure.SLOT_FULL,
                "You have reached the maximum armory slots (" + maxSlots + ").");
        }
        return VaultResult.success();
    }

    @Override
    public VaultResult<Void> apply(UUID playerId, UpgradeContext context) {
        VaultResult<Void> validation = validate(playerId, context);
        if (!validation.succeeded()) return validation;
        return context.armoryService().addSlots(playerId, count);
    }
}
