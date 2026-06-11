package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import java.util.UUID;

public final class StorageSlotsEffect implements UpgradeEffect {

    private final int count;

    public StorageSlotsEffect(int count) {
        this.count = count;
    }

    @Override
    public void apply(UUID playerId, HavenVaultBankService bankService, HavenVaultStorageService storageService) {
        storageService.addSlots(playerId, count);
    }
}
