package dev.invisiblespiders.havenvault.plugin;

import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.service.ArmoryServiceImpl;
import dev.invisiblespiders.havenvault.plugin.service.BankServiceImpl;
import dev.invisiblespiders.havenvault.plugin.service.StorageServiceImpl;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public final class HavenVaultPlugin extends JavaPlugin {
    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResource("messages.yml", false);

        getServer().getServicesManager().register(
            HavenVaultStorageService.class,
            new StorageServiceImpl(),
            this,
            ServicePriority.Normal
        );
        getServer().getServicesManager().register(
            HavenVaultBankService.class,
            new BankServiceImpl(),
            this,
            ServicePriority.Normal
        );
        getServer().getServicesManager().register(
            HavenVaultArmoryService.class,
            new ArmoryServiceImpl(),
            this,
            ServicePriority.Normal
        );

        getLogger().info("HavenVault enabled.");
    }

    @Override
    public void onDisable() {
        getServer().getServicesManager().unregisterAll(this);

        getLogger().info("HavenVault disabled.");
    }
}
