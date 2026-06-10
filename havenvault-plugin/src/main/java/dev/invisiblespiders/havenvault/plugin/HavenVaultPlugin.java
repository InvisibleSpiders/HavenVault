package dev.invisiblespiders.havenvault.plugin;

import dev.invisiblespiders.haven.api.HavenAPI;
import dev.invisiblespiders.haven.api.service.HavenDataSource;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.persistence.HavenVaultMigrations;
import dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRepository;
import dev.invisiblespiders.havenvault.plugin.service.ArmoryServiceImpl;
import dev.invisiblespiders.havenvault.plugin.service.BankServiceImpl;
import dev.invisiblespiders.havenvault.plugin.service.StorageServiceImpl;
import java.sql.SQLException;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public final class HavenVaultPlugin extends JavaPlugin {
    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResource("messages.yml", false);

        StorageSlotRepository storageRepository;
        try {
            HavenDataSource havenDataSource = HavenAPI.get(HavenDataSource.class);
            HavenVaultMigrations.register(havenDataSource, this);
            storageRepository = new StorageSlotRepository(havenDataSource.getDataSource());
        } catch (SQLException | RuntimeException exception) {
            handleMigrationFailure(exception);
            return;
        }

        getServer().getServicesManager().register(
            HavenVaultStorageService.class,
            new StorageServiceImpl(storageRepository),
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

    private void handleMigrationFailure(Exception exception) {
        getLogger().severe("Failed to migrate HavenVault database: " + exception.getMessage());
        getServer().getPluginManager().disablePlugin(this);
    }

    @Override
    public void onDisable() {
        getServer().getServicesManager().unregisterAll(this);

        getLogger().info("HavenVault disabled.");
    }
}
