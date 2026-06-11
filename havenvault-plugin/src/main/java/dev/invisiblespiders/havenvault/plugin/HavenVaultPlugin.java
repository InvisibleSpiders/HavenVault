package dev.invisiblespiders.havenvault.plugin;

import dev.invisiblespiders.haven.api.HavenAPI;
import dev.invisiblespiders.haven.api.service.HavenDataSource;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.backup.ArmoryBackupSystem;
import dev.invisiblespiders.havenvault.plugin.backup.BackupManager;
import dev.invisiblespiders.havenvault.plugin.backup.BackupSystem;
import dev.invisiblespiders.havenvault.plugin.backup.BankBackupSystem;
import dev.invisiblespiders.havenvault.plugin.backup.StorageBackupSystem;
import dev.invisiblespiders.havenvault.plugin.backup.UpgradesBackupSystem;
import dev.invisiblespiders.havenvault.plugin.command.VaultCommand;
import dev.invisiblespiders.havenvault.plugin.persistence.HavenVaultMigrations;
import dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRepository;
import dev.invisiblespiders.havenvault.plugin.service.ArmoryServiceImpl;
import dev.invisiblespiders.havenvault.plugin.service.BankServiceImpl;
import dev.invisiblespiders.havenvault.plugin.service.StorageServiceImpl;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public final class HavenVaultPlugin extends JavaPlugin {

    private static final int BACKUP_CHECK_TICKS = 6000; // 5 minutes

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

        BackupManager backupManager = createBackupManager(storageRepository);
        Objects.requireNonNull(getCommand("vault"), "vault command not registered in plugin.yml")
            .setExecutor(new VaultCommand(this, backupManager));

        getServer().getScheduler().runTaskTimerAsynchronously(this, () -> {
            backupManager.runScheduledBackup().stream()
                .filter(r -> r.status() == dev.invisiblespiders.havenvault.plugin.backup.BackupStatus.FAILED)
                .forEach(r -> getLogger().warning("Backup failed for system '" + r.systemName() + "': " + r.errorMessage()));
        }, BACKUP_CHECK_TICKS, BACKUP_CHECK_TICKS);

        getLogger().info("HavenVault enabled.");
    }

    private BackupManager createBackupManager(StorageSlotRepository storageRepository) {
        Path backupRoot = getDataFolder().toPath().resolve("backups");
        int retainDays = getConfig().getInt("backups.retain-days", 14);
        List<BackupSystem> systems = List.of(
            new StorageBackupSystem(storageRepository),
            new BankBackupSystem(),
            new ArmoryBackupSystem(),
            new UpgradesBackupSystem()
        );
        return new BackupManager(systems, backupRoot, retainDays, Clock.systemDefaultZone());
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
