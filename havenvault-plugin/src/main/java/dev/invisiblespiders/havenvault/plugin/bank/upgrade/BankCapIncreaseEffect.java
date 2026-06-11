package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import java.math.BigDecimal;
import java.util.UUID;

public final class BankCapIncreaseEffect implements UpgradeEffect {

    private final BigDecimal delta;

    public BankCapIncreaseEffect(BigDecimal delta) {
        this.delta = delta;
    }

    @Override
    public void apply(UUID playerId, HavenVaultBankService bankService, HavenVaultStorageService storageService) {
        bankService.increaseBankCap(playerId, delta);
    }
}
