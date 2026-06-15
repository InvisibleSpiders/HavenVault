package dev.invisiblespiders.havenvault.plugin.upgrade;

import dev.invisiblespiders.haven.api.upgrade.HavenUpgradeService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;

public final class HavenVaultUpgradeRuntime {
    private final Supplier<HavenUpgradeService> upgradeService;
    private final HavenVaultBankService bankService;
    private final HavenVaultStorageService storageService;
    private final HavenVaultArmoryService armoryService;
    private final Logger logger;

    public HavenVaultUpgradeRuntime(
        Supplier<HavenUpgradeService> upgradeService,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenVaultArmoryService armoryService,
        Logger logger
    ) {
        this.upgradeService = Objects.requireNonNull(upgradeService, "upgradeService");
        this.bankService = Objects.requireNonNull(bankService, "bankService");
        this.storageService = Objects.requireNonNull(storageService, "storageService");
        this.armoryService = Objects.requireNonNull(armoryService, "armoryService");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    public boolean reload(YamlConfiguration upgradesConfig) {
        Objects.requireNonNull(upgradesConfig, "upgradesConfig");
        HavenVaultUpgradeConfig config;
        try {
            config = HavenVaultUpgradeConfig.from(upgradesConfig);
        } catch (RuntimeException exception) {
            unregister();
            logger.warning("Invalid upgrades.yml; HavenVault upgrade provider disabled: " + exception.getMessage());
            return false;
        }

        try {
            HavenUpgradeService service = upgradeService.get();
            service.unregisterProvider(HavenVaultUpgradeProvider.ID);
            service.registerProvider(new HavenVaultUpgradeProvider(
                config,
                bankService,
                storageService,
                armoryService
            ));
            return true;
        } catch (RuntimeException exception) {
            logger.warning("HavenUpgradeService not available; HavenVault upgrade provider disabled: "
                + exception.getMessage());
            return false;
        }
    }

    public void unregister() {
        try {
            upgradeService.get().unregisterProvider(HavenVaultUpgradeProvider.ID);
        } catch (RuntimeException ignored) {
        }
    }
}
