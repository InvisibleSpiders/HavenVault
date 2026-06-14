package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import dev.invisiblespiders.havenvault.api.model.VaultResult;
import java.math.BigDecimal;
import java.util.UUID;

public final class BankCapIncreaseEffect implements UpgradeEffect {

    private final BigDecimal delta;

    public BankCapIncreaseEffect(BigDecimal delta) {
        this.delta = delta;
    }

    @Override
    public VaultResult<Void> apply(UUID playerId, UpgradeContext context) {
        VaultResult<?> result = context.bankService().increaseBankCap(playerId, delta);
        if (result.succeeded()) return VaultResult.success();
        return VaultResult.failure(result.failure().orElseThrow(), result.message());
    }

    @Override
    public VaultResult<Void> rollback(UUID playerId, UpgradeContext context) {
        VaultResult<?> result = context.bankService().increaseBankCap(playerId, delta.negate());
        if (result.succeeded()) return VaultResult.success();
        return VaultResult.failure(result.failure().orElseThrow(), result.message());
    }
}
