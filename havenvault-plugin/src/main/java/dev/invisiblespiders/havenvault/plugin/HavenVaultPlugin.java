package dev.invisiblespiders.havenvault.plugin;

import dev.invisiblespiders.haven.api.HavenAPI;
import dev.invisiblespiders.haven.api.service.HavenDataSource;
import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.haven.api.service.HavenSuiteRegistry;
import dev.invisiblespiders.haven.api.reward.HavenRewardService;
import dev.invisiblespiders.haven.api.upgrade.HavenUpgradeService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.backup.ArmoryBackupSystem;
import dev.invisiblespiders.havenvault.plugin.backup.BackupManager;
import dev.invisiblespiders.havenvault.plugin.backup.BackupSystem;
import dev.invisiblespiders.havenvault.plugin.backup.BackupStatus;
import dev.invisiblespiders.havenvault.plugin.backup.BankBackupSystem;
import dev.invisiblespiders.havenvault.plugin.backup.ServerBankBackupSystem;
import dev.invisiblespiders.havenvault.plugin.backup.StorageBackupSystem;
import dev.invisiblespiders.havenvault.plugin.backup.UpgradesBackupSystem;
import dev.invisiblespiders.havenvault.plugin.bank.BankInterestConfig;
import dev.invisiblespiders.havenvault.plugin.claim.BukkitHavenClaimsLimitService;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimChunkUpgradeService;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimLimitService;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimUpgradeConfig;
import dev.invisiblespiders.havenvault.plugin.bank.BankInterestEngine;
import dev.invisiblespiders.havenvault.plugin.bank.BankLoginListener;
import dev.invisiblespiders.havenvault.plugin.bank.MoneyFormatter;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.armory.ArmoryItemValidator;
import dev.invisiblespiders.havenvault.plugin.command.ArmoryCommand;
import dev.invisiblespiders.havenvault.plugin.command.BankCommand;
import dev.invisiblespiders.havenvault.plugin.command.DepositCommand;
import dev.invisiblespiders.havenvault.plugin.command.ServerBankCommand;
import dev.invisiblespiders.havenvault.plugin.command.StorageCommand;
import dev.invisiblespiders.havenvault.plugin.command.VaultCommand;
import dev.invisiblespiders.havenvault.plugin.menu.ArmoryMenuListener;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.menu.StorageMenuListener;
import dev.invisiblespiders.havenvault.plugin.persistence.HavenVaultMigrations;
import dev.invisiblespiders.havenvault.plugin.persistence.bank.BankAccountRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.armory.ArmorySlotRepository;
import dev.invisiblespiders.havenvault.plugin.service.ArmoryServiceImpl;
import dev.invisiblespiders.havenvault.plugin.service.BankServiceImpl;
import dev.invisiblespiders.havenvault.plugin.service.ServerBankService;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankHistorySettings;
import dev.invisiblespiders.havenvault.plugin.service.StorageServiceImpl;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankMilestones;
import dev.invisiblespiders.havenvault.plugin.serverbank.event.ServerBankEventExecutor;
import dev.invisiblespiders.havenvault.plugin.serverbank.reward.ServerBankRewardProvider;
import dev.invisiblespiders.havenvault.plugin.serverbank.reward.ServerBankRewardSettings;
import dev.invisiblespiders.havenvault.plugin.storage.ItemBlacklist;
import dev.invisiblespiders.havenvault.plugin.suite.VaultSuiteEntry;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import dev.invisiblespiders.havenvault.plugin.text.TextFormatter;
import dev.invisiblespiders.havenvault.plugin.upgrade.HavenVaultUpgradeProvider;
import dev.invisiblespiders.havenvault.plugin.upgrade.HavenVaultUpgradeRuntime;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public final class HavenVaultPlugin extends JavaPlugin {

    private static final int BACKUP_CHECK_TICKS = 6000;

    private final AtomicReference<YamlConfiguration> messagesRef = new AtomicReference<>();
    private final AtomicReference<GuiSettings> guiRef = new AtomicReference<>();
    private final AtomicReference<ArmoryItemValidator> validatorRef = new AtomicReference<>();
    private final AtomicReference<ItemBlacklist> blacklistRef = new AtomicReference<>();
    private final AtomicReference<UpgradeRegistry> upgradeRegistryRef = new AtomicReference<>();
    private HavenVaultUpgradeRuntime upgradeRuntime;
    private ServerBankEventExecutor serverBankEventExecutor;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        boolean configHasNew = detectNewConfigKeys();
        getConfig().options().copyDefaults(true);
        saveConfig();
        // Use non-short-circuit | so both files are always merged
        boolean anyNewDefaults = configHasNew
            | mergeDefaults("messages.yml")
            | mergeDefaults("gui.yml")
            | mergeDefaults("upgrades.yml");

        StorageSlotRepository storageRepository;
        BankAccountRepository bankRepository;
        ServerBankRepository serverBankRepository;
        ArmorySlotRepository armoryRepository;
        try {
            HavenDataSource havenDataSource = HavenAPI.get(HavenDataSource.class);
            HavenVaultMigrations.register(havenDataSource, this);
            storageRepository = new StorageSlotRepository(havenDataSource.getDataSource());
            bankRepository = new BankAccountRepository(havenDataSource.getDataSource());
            serverBankRepository = new ServerBankRepository(havenDataSource.getDataSource());
            armoryRepository = new ArmorySlotRepository(havenDataSource.getDataSource());
        } catch (SQLException | RuntimeException exception) {
            handleMigrationFailure(exception);
            return;
        }

        StorageServiceImpl storageService = new StorageServiceImpl(storageRepository);

        HavenEconomyService economyService = resolveEconomy();

        ClaimLimitService landClaimsLimitService = resolveHavenClaims();
        ClaimUpgradeConfig claimUpgradeConfig = ClaimUpgradeConfig.from(getConfig());
        ClaimChunkUpgradeService claimUpgradeService =
            new ClaimChunkUpgradeService(claimUpgradeConfig, landClaimsLimitService, getLogger());

        String bankCurrencyId = getConfig().getString("bank.economy.currency-id", "");
        if (economyService != null && !bankCurrencyId.isBlank()) {
            economyService.setMoneyCurrencyId(bankCurrencyId);
        }

        BankInterestConfig bankConfig = BankInterestConfig.from(getConfig());
        BankInterestEngine interestEngine =
            new BankInterestEngine(bankConfig, Clock.system(bankConfig.zoneId()));
        BankServiceImpl bankService =
            new BankServiceImpl(bankRepository, economyService, interestEngine);
        ServerBankMilestones serverBankMilestones = ServerBankMilestones.from(getConfig(), getLogger());
        ServerBankHistorySettings serverBankHistorySettings = ServerBankHistorySettings.from(getConfig());
        ServerBankRewardSettings serverBankRewardSettings = ServerBankRewardSettings.from(getConfig());
        HavenRewardService rewardService = resolveRewards();
        ServerBankService serverBankService =
            new ServerBankService(
                serverBankRepository,
                bankRepository,
                economyService,
                serverBankMilestones,
                rewardService,
                serverBankRewardSettings,
                Clock.systemUTC(),
                getLogger()
            );
        serverBankEventExecutor = new ServerBankEventExecutor(serverBankService);

        UpgradeRegistry upgradeRegistry = UpgradeRegistry.from(new YamlConfiguration(), getLogger());
        boolean serverBankEnabled = getConfig().getBoolean("server-bank.enabled", true);

        getServer().getServicesManager().register(
            HavenVaultStorageService.class, storageService, this, ServicePriority.Normal);
        getServer().getServicesManager().register(
            HavenVaultBankService.class, bankService, this, ServicePriority.Normal);
        getServer().getServicesManager().register(
            ServerBankEventExecutor.class, serverBankEventExecutor, this, ServicePriority.Normal);
        int maxArmorySets = Math.max(1, getConfig().getInt("armory.max-sets", 9));
        int defaultArmorySlots = Math.max(0, Math.min(
            getConfig().getInt("armory.default-slots", 1),
            maxArmorySets
        ));
        ArmoryServiceImpl armoryService = new ArmoryServiceImpl(armoryRepository, defaultArmorySlots);
        getServer().getServicesManager().register(
            HavenVaultArmoryService.class, armoryService, this, ServicePriority.Normal);

        YamlConfiguration upgradesConfig = YamlConfiguration.loadConfiguration(
            getDataFolder().toPath().resolve("upgrades.yml").toFile());
        upgradeRuntime = new HavenVaultUpgradeRuntime(
            () -> HavenAPI.get(HavenUpgradeService.class),
            bankService,
            storageService,
            armoryService,
            getLogger()
        );
        upgradeRuntime.reload(upgradesConfig);
        if (rewardService != null) {
            try {
                rewardService.unregisterProvider(ServerBankRewardProvider.ID);
                rewardService.registerProvider(new ServerBankRewardProvider(economyService, getLogger()));
            } catch (RuntimeException e) {
                getLogger().warning("Could not register HavenVault server-bank reward provider: " + e.getMessage());
            }
        }

        ArmoryItemValidator armoryValidator = ArmoryItemValidator.from(getConfig());

        ItemBlacklist itemBlacklist = new ItemBlacklist(getConfig(), getLogger());

        YamlConfiguration messages = YamlConfiguration.loadConfiguration(
            getDataFolder().toPath().resolve("messages.yml").toFile());
        YamlConfiguration guiConfig = YamlConfiguration.loadConfiguration(
            getDataFolder().toPath().resolve("gui.yml").toFile());
        TextFormatter textFormatter = new TextFormatter();
        MoneyFormatter moneyFormatter = MoneyFormatter.from(getConfig(), economyService);
        Messages messagesService = new Messages(messagesRef::get, textFormatter);
        GuiSettings gui = GuiSettings.from(guiConfig, textFormatter);

        messagesRef.set(messages);
        guiRef.set(gui);
        validatorRef.set(armoryValidator);
        blacklistRef.set(itemBlacklist);
        upgradeRegistryRef.set(upgradeRegistry);

        if (anyNewDefaults) {
            String notifyMsg = messages.getString(
                "admin.config-updated",
                "&6[HavenVault] &eNew config entries were added. Review config.yml, messages.yml, gui.yml, and upgrades.yml.");
            getServer().getPluginManager().registerEvents(
                new ConfigUpdateNotifier(messagesService), this);
            getLogger().info("New default config entries detected — admin notification queued.");
        }

        try {
            HavenSuiteRegistry suiteRegistry =
                HavenAPI.get(HavenSuiteRegistry.class);
            suiteRegistry.register(new VaultSuiteEntry(
                this, messagesRef, guiRef, validatorRef, blacklistRef, upgradeRegistryRef,
                claimUpgradeService, economyService, upgradeRuntime::reload));
        } catch (IllegalStateException e) {
            getLogger().warning("HavenSuiteRegistry not available — reload via /haven reload will not work: "
                + e.getMessage());
        }

        getServer().getPluginManager().registerEvents(
            new StorageMenuListener(storageService, () -> guiRef.get().storage, blacklistRef::get, messagesService), this);
        getServer().getPluginManager().registerEvents(
            new BankLoginListener(bankService, serverBankService, moneyFormatter, messagesService), this);
        getServer().getPluginManager().registerEvents(
            new ArmoryMenuListener(armoryService, validatorRef::get, () -> guiRef.get().armory, messagesService), this);

        BackupManager backupManager =
            createBackupManager(storageRepository, bankRepository, serverBankRepository, armoryRepository);
        VaultCommand vaultCommand = new VaultCommand(
            this, backupManager, storageService, bankService,
            serverBankEnabled ? serverBankService : null, armoryService, moneyFormatter, upgradeRegistryRef::get,
            () -> guiRef.get().vaultDialog, () -> guiRef.get().serverBankDialog,
            () -> serverBankHistorySettings, this::resolvePlayer, messagesService, landClaimsLimitService);

        Objects.requireNonNull(getCommand("hvault"), "hvault command not in plugin.yml")
            .setExecutor(vaultCommand);
        Objects.requireNonNull(getCommand("hvault")).setTabCompleter(vaultCommand);
        Objects.requireNonNull(getCommand("storage"), "storage command not in plugin.yml")
            .setExecutor(new StorageCommand(storageService, () -> guiRef.get().storage, messagesService));
        Objects.requireNonNull(getCommand("deposit"), "deposit command not in plugin.yml")
            .setExecutor(new DepositCommand(storageService, blacklistRef::get, messagesService));

        BankCommand bankCommand = new BankCommand(bankService, storageService, economyService, moneyFormatter,
            upgradeRegistryRef::get, serverBankEnabled ? serverBankService : null,
            armoryService,
            () -> guiRef.get().bankDialog, () -> guiRef.get().serverBankDialog,
            () -> serverBankHistorySettings, messagesService, claimUpgradeService);
        Objects.requireNonNull(getCommand("bank"), "bank command not in plugin.yml")
            .setExecutor(bankCommand);
        Objects.requireNonNull(getCommand("bank")).setTabCompleter(bankCommand);

        if (serverBankEnabled) {
            ServerBankCommand serverBankCommand =
                new ServerBankCommand(
                    serverBankService,
                    bankService,
                    storageService,
                    economyService,
                    moneyFormatter,
                    upgradeRegistryRef::get,
                    () -> guiRef.get().bankDialog,
                    () -> guiRef.get().serverBankDialog,
                    () -> serverBankHistorySettings,
                    messagesService
                );
            Objects.requireNonNull(getCommand("serverbank"), "serverbank command not in plugin.yml")
                .setExecutor(serverBankCommand);
            Objects.requireNonNull(getCommand("serverbank")).setTabCompleter(serverBankCommand);
        }

        ArmoryCommand armoryCommand = new ArmoryCommand(armoryService, validatorRef::get,
            () -> guiRef.get().armory, messagesService);
        Objects.requireNonNull(getCommand("armory"), "armory command not in plugin.yml")
            .setExecutor(armoryCommand);
        Objects.requireNonNull(getCommand("armory")).setTabCompleter(armoryCommand);

        getServer().getScheduler().runTaskTimerAsynchronously(this, () ->
            backupManager.runScheduledBackup().stream()
                .filter(r -> r.status() == BackupStatus.FAILED)
                .forEach(r -> getLogger().warning(
                    "Backup failed for " + r.systemName() + ": " + r.errorMessage())),
            BACKUP_CHECK_TICKS, BACKUP_CHECK_TICKS);

        getLogger().info("HavenVault enabled.");
    }

    /**
     * Merges new default keys from the jar resource into the on-disk file.
     * Existing user values are never overwritten — only absent keys are added.
     * Returns true if at least one new key was added.
     */
    private boolean mergeDefaults(String resourceName) {
        java.io.File file = new java.io.File(getDataFolder(), resourceName);
        if (!file.exists()) {
            saveResource(resourceName, false);
            return true;
        }
        InputStream defaultStream = getResource(resourceName);
        if (defaultStream == null) return false;
        YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
            new InputStreamReader(defaultStream, StandardCharsets.UTF_8));
        YamlConfiguration current = YamlConfiguration.loadConfiguration(file);
        Set<String> newKeys = new HashSet<>(defaults.getKeys(true));
        newKeys.removeAll(current.getKeys(true));
        current.setDefaults(defaults);
        current.options().copyDefaults(true);
        try {
            current.save(file);
        } catch (IOException e) {
            getLogger().warning("Could not update " + resourceName + ": " + e.getMessage());
        }
        return !newKeys.isEmpty();
    }

    private boolean detectNewConfigKeys() {
        InputStream defaultStream = getResource("config.yml");
        if (defaultStream == null) return false;
        YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
            new InputStreamReader(defaultStream, StandardCharsets.UTF_8));
        Set<String> existing = getConfig().getKeys(true);
        return defaults.getKeys(true).stream().anyMatch(k -> !existing.contains(k));
    }

    private HavenEconomyService resolveEconomy() {
        try {
            return HavenAPI.get(HavenEconomyService.class);
        } catch (RuntimeException e) {
            getLogger().warning("Economy service unavailable — bank deposit/withdraw disabled: "
                + e.getMessage());
            return null;
        }
    }

    private ClaimLimitService resolveHavenClaims() {
        return BukkitHavenClaimsLimitService.resolve(
                getServer().getPluginManager(),
                getServer().getServicesManager(),
                getLogger()
            )
            .orElse(null);
    }

    private HavenRewardService resolveRewards() {
        try {
            return HavenAPI.get(HavenRewardService.class);
        } catch (RuntimeException e) {
            getLogger().warning("Reward service unavailable - server-bank offline reward queue disabled: "
                + e.getMessage());
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private Optional<UUID> resolvePlayer(String name) {
        Player online = getServer().getPlayerExact(name);
        if (online != null) return Optional.of(online.getUniqueId());
        OfflinePlayer offline = getServer().getOfflinePlayer(name);
        return offline.hasPlayedBefore() ? Optional.of(offline.getUniqueId()) : Optional.empty();
    }

    private BackupManager createBackupManager(
        StorageSlotRepository storageRepository,
        BankAccountRepository bankRepository,
        ServerBankRepository serverBankRepository,
        ArmorySlotRepository armoryRepository
    ) {
        Path backupRoot = getDataFolder().toPath().resolve("backups");
        int retainDays = getConfig().getInt("backups.retain-days", 14);
        List<BackupSystem> systems = List.of(
            new StorageBackupSystem(storageRepository),
            new BankBackupSystem(bankRepository),
            new ServerBankBackupSystem(serverBankRepository),
            new ArmoryBackupSystem(armoryRepository),
            new UpgradesBackupSystem(bankRepository)
        );
        return new BackupManager(systems, backupRoot, retainDays, Clock.systemDefaultZone());
    }

    private void handleMigrationFailure(Exception exception) {
        getLogger().severe("Failed to migrate HavenVault database: " + exception.getMessage());
        getServer().getPluginManager().disablePlugin(this);
    }

    @Override
    public void onDisable() {
        if (upgradeRuntime != null) {
            upgradeRuntime.unregister();
        } else {
            try {
                HavenUpgradeService upgradeService = HavenAPI.get(HavenUpgradeService.class);
                upgradeService.unregisterProvider(HavenVaultUpgradeProvider.ID);
            } catch (RuntimeException ignored) {}
        }
        try {
            HavenRewardService rewardService = HavenAPI.get(HavenRewardService.class);
            rewardService.unregisterProvider(ServerBankRewardProvider.ID);
        } catch (RuntimeException ignored) {}
        try {
            HavenSuiteRegistry suiteRegistry = HavenAPI.get(HavenSuiteRegistry.class);
            suiteRegistry.unregister("HavenVault");
        } catch (IllegalStateException ignored) {}
        getServer().getServicesManager().unregisterAll(this);
        serverBankEventExecutor = null;
        getLogger().info("HavenVault disabled.");
    }
}
