package dev.invisiblespiders.havenvault.plugin.claim;

import com.nick.landclaims.api.limit.LandClaimsLimitService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeEffect;
import java.util.Objects;
import java.util.UUID;

public final class ClaimChunkLimitEffect implements UpgradeEffect {

    private final LandClaimsLimitService limitService;
    private final int chunks;

    public ClaimChunkLimitEffect(LandClaimsLimitService limitService, int chunks) {
        this.limitService = Objects.requireNonNull(limitService, "limitService");
        if (chunks < 1) throw new IllegalArgumentException("chunks must be >= 1");
        this.chunks = chunks;
    }

    @Override
    public void apply(UUID playerId, HavenVaultBankService bankService,
                      HavenVaultStorageService storageService) {
        limitService.addChunks(playerId, chunks);
    }
}
