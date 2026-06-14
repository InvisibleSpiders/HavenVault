package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import java.util.Objects;

public record UpgradeContext(
    HavenVaultBankService bankService,
    HavenVaultStorageService storageService,
    HavenVaultArmoryService armoryService
) {
    public UpgradeContext {
        Objects.requireNonNull(bankService, "bankService");
        Objects.requireNonNull(storageService, "storageService");
    }
}
