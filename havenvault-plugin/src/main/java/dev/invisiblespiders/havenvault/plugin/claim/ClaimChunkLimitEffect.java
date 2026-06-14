package dev.invisiblespiders.havenvault.plugin.claim;

import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeContext;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeEffect;
import java.util.Objects;
import java.util.UUID;

public final class ClaimChunkLimitEffect implements UpgradeEffect {

    private final ClaimLimitService limitService;
    private final int chunks;

    public ClaimChunkLimitEffect(ClaimLimitService limitService, int chunks) {
        this.limitService = Objects.requireNonNull(limitService, "limitService");
        if (chunks < 1) throw new IllegalArgumentException("chunks must be >= 1");
        this.chunks = chunks;
    }

    @Override
    public VaultResult<Void> apply(UUID playerId, UpgradeContext context) {
        limitService.addChunks(playerId, chunks);
        return VaultResult.success();
    }

    @Override
    public VaultResult<Void> rollback(UUID playerId, UpgradeContext context) {
        limitService.removeChunks(playerId, chunks);
        return VaultResult.success();
    }
}
