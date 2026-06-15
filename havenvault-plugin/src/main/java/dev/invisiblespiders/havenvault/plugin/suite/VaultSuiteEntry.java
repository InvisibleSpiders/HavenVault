package dev.invisiblespiders.havenvault.plugin.suite;

import dev.invisiblespiders.haven.api.model.ReloadResult;
import dev.invisiblespiders.haven.api.model.SuiteHealthReport;
import dev.invisiblespiders.haven.api.model.SuiteHealthSeverity;
import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.haven.api.service.HavenSuiteEntry;
import dev.invisiblespiders.havenvault.plugin.armory.ArmoryItemValidator;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimChunkUpgradeService;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimUpgradeConfig;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.storage.ItemBlacklist;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public final class VaultSuiteEntry implements HavenSuiteEntry {

    private final JavaPlugin plugin;
    private final AtomicReference<YamlConfiguration> messagesRef;
    private final AtomicReference<GuiSettings> guiRef;
    private final AtomicReference<ArmoryItemValidator> validatorRef;
    private final AtomicReference<ItemBlacklist> blacklistRef;
    private final AtomicReference<UpgradeRegistry> upgradeRegistryRef;
    private final ClaimChunkUpgradeService claimUpgradeService;
    private final HavenEconomyService economyService;
    private final Consumer<YamlConfiguration> upgradeReload;

    public VaultSuiteEntry(
        JavaPlugin plugin,
        AtomicReference<YamlConfiguration> messagesRef,
        AtomicReference<GuiSettings> guiRef,
        AtomicReference<ArmoryItemValidator> validatorRef,
        AtomicReference<ItemBlacklist> blacklistRef,
        AtomicReference<UpgradeRegistry> upgradeRegistryRef,
        ClaimChunkUpgradeService claimUpgradeService,
        HavenEconomyService economyService
    ) {
        this(
            plugin,
            messagesRef,
            guiRef,
            validatorRef,
            blacklistRef,
            upgradeRegistryRef,
            claimUpgradeService,
            economyService,
            null
        );
    }

    public VaultSuiteEntry(
        JavaPlugin plugin,
        AtomicReference<YamlConfiguration> messagesRef,
        AtomicReference<GuiSettings> guiRef,
        AtomicReference<ArmoryItemValidator> validatorRef,
        AtomicReference<ItemBlacklist> blacklistRef,
        AtomicReference<UpgradeRegistry> upgradeRegistryRef,
        ClaimChunkUpgradeService claimUpgradeService,
        HavenEconomyService economyService,
        Consumer<YamlConfiguration> upgradeReload
    ) {
        this.plugin = plugin;
        this.messagesRef = messagesRef;
        this.guiRef = guiRef;
        this.validatorRef = validatorRef;
        this.blacklistRef = blacklistRef;
        this.upgradeRegistryRef = upgradeRegistryRef;
        this.claimUpgradeService = claimUpgradeService;
        this.economyService = economyService;
        this.upgradeReload = upgradeReload;
    }

    @Override
    public String pluginName() { return "HavenVault"; }

    @Override
    public String pluginVersion() { return plugin.getPluginMeta().getVersion(); }

    @Override
    public List<SuiteHealthReport> health() {
        List<SuiteHealthReport> reports = new ArrayList<>();
        reports.add(checkConfig());
        reports.add(checkGui());
        reports.add(checkMessages());
        return reports;
    }

    @Override
    public ReloadResult reload() {
        try {
            plugin.reloadConfig();
            messagesRef.set(loadYaml("messages.yml"));
            guiRef.set(GuiSettings.from(loadYaml("gui.yml")));
            validatorRef.set(ArmoryItemValidator.from(plugin.getConfig()));
            blacklistRef.set(new ItemBlacklist(plugin.getConfig(), plugin.getLogger()));
            upgradeRegistryRef.set(UpgradeRegistry.from(new YamlConfiguration(), plugin.getLogger()));
            if (upgradeReload != null) {
                upgradeReload.accept(loadYaml("upgrades.yml"));
            }
            if (claimUpgradeService != null) {
                claimUpgradeService.reload(ClaimUpgradeConfig.from(plugin.getConfig()));
            }
            String bankCurrencyId = plugin.getConfig().getString("bank.economy.currency-id", "");
            if (economyService != null && bankCurrencyId != null && !bankCurrencyId.isBlank()) {
                economyService.setMoneyCurrencyId(bankCurrencyId);
            }
            return ReloadResult.ok("HavenVault config, messages, GUI, validators reloaded. Bank interest requires restart.");
        } catch (Exception e) {
            return ReloadResult.fail("HavenVault reload failed: " + e.getMessage());
        }
    }

    private YamlConfiguration loadYaml(String name) {
        return YamlConfiguration.loadConfiguration(
            new File(plugin.getDataFolder(), name));
    }

    private SuiteHealthReport checkConfig() {
        boolean ok = plugin.getConfig() != null;
        return new SuiteHealthReport(
            ok ? SuiteHealthSeverity.PASS : SuiteHealthSeverity.FAIL,
            "config", ok ? "config.yml loaded" : "config.yml missing");
    }

    private SuiteHealthReport checkGui() {
        boolean ok = guiRef.get() != null;
        return new SuiteHealthReport(
            ok ? SuiteHealthSeverity.PASS : SuiteHealthSeverity.FAIL,
            "gui", ok ? "gui.yml loaded" : "gui.yml missing");
    }

    private SuiteHealthReport checkMessages() {
        boolean ok = messagesRef.get() != null;
        return new SuiteHealthReport(
            ok ? SuiteHealthSeverity.PASS : SuiteHealthSeverity.FAIL,
            "messages", ok ? "messages.yml loaded" : "messages.yml missing");
    }
}
