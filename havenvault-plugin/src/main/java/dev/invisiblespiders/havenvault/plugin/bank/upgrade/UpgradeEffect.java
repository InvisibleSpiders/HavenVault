package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import dev.invisiblespiders.havenvault.api.model.VaultResult;
import java.util.UUID;

public interface UpgradeEffect {
    default VaultResult<Void> validate(UUID playerId, UpgradeContext context) {
        return VaultResult.success();
    }

    VaultResult<Void> apply(UUID playerId, UpgradeContext context);

    default VaultResult<Void> rollback(UUID playerId, UpgradeContext context) {
        return VaultResult.success();
    }
}
