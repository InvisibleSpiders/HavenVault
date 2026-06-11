package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import java.util.UUID;

@FunctionalInterface
public interface UpgradeEffect {
    void apply(UUID playerId, HavenVaultBankService bankService, HavenVaultStorageService storageService);
}
