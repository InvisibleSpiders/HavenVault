package dev.invisiblespiders.havenvault.plugin.upgrade;

import dev.invisiblespiders.haven.api.upgrade.UpgradeContext;
import dev.invisiblespiders.haven.api.upgrade.UpgradeEffect;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import java.util.Objects;

public final class StorageSlotsEffect implements UpgradeEffect {
    public static final String TYPE = "storage-slots";

    private final HavenVaultStorageService storageService;
    private final int count;

    public StorageSlotsEffect(HavenVaultStorageService storageService, int count) {
        this.storageService = Objects.requireNonNull(storageService, "storageService");
        if (count < 1) {
            throw new IllegalArgumentException("count must be >= 1");
        }
        this.count = count;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void apply(UpgradeContext context) {
        requireSuccess(storageService.addSlots(context.targetPlayerId(), count));
    }

    @Override
    public void rollback(UpgradeContext context) {
        requireSuccess(storageService.removeSlots(context.targetPlayerId(), count, false));
    }

    private static void requireSuccess(VaultResult<?> result) {
        if (!result.succeeded()) {
            throw new IllegalStateException(result.message());
        }
    }
}
