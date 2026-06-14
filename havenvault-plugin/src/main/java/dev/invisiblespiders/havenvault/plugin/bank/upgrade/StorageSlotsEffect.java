package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import dev.invisiblespiders.havenvault.api.model.VaultResult;
import java.util.UUID;

public final class StorageSlotsEffect implements UpgradeEffect {

    private final int count;

    public StorageSlotsEffect(int count) {
        this.count = count;
    }

    @Override
    public VaultResult<Void> apply(UUID playerId, UpgradeContext context) {
        return context.storageService().addSlots(playerId, count);
    }

    @Override
    public VaultResult<Void> rollback(UUID playerId, UpgradeContext context) {
        return context.storageService().removeSlots(playerId, count, false);
    }
}
