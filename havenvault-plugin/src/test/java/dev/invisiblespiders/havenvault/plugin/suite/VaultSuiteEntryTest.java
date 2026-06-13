package dev.invisiblespiders.havenvault.plugin.suite;

import dev.invisiblespiders.haven.api.model.SuiteHealthSeverity;
import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.plugin.armory.ArmoryItemValidator;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimChunkUpgradeService;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimUpgradeConfig;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.storage.ItemBlacklist;
import io.papermc.paper.plugin.configuration.PluginMeta;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VaultSuiteEntryTest {

    @Test
    void pluginNameIsHavenVault() {
        VaultSuiteEntry entry = entry();
        assertEquals("HavenVault", entry.pluginName());
    }

    @Test
    void healthReturnsThreeChecks() {
        VaultSuiteEntry entry = entry();
        assertEquals(3, entry.health().size());
    }

    @Test
    void healthPassesWhenRefsArePopulated() {
        VaultSuiteEntry entry = entry();
        assertTrue(entry.health().stream()
            .allMatch(r -> r.severity() == SuiteHealthSeverity.PASS));
    }

    @Test
    void healthFailsGuiCheckWhenGuiRefIsNull() {
        AtomicReference<YamlConfiguration> messagesRef = new AtomicReference<>(new YamlConfiguration());
        AtomicReference<GuiSettings> guiRef = new AtomicReference<>(null);
        AtomicReference<ArmoryItemValidator> validatorRef = new AtomicReference<>(mock(ArmoryItemValidator.class));
        AtomicReference<ItemBlacklist> blacklistRef = new AtomicReference<>(mock(ItemBlacklist.class));
        AtomicReference<UpgradeRegistry> upgradeRef = new AtomicReference<>(mock(UpgradeRegistry.class));
        VaultSuiteEntry e = new VaultSuiteEntry(
            mockPlugin(), messagesRef, guiRef, validatorRef, blacklistRef, upgradeRef, null, null);
        assertTrue(e.health().stream()
            .anyMatch(r -> r.severity() == SuiteHealthSeverity.FAIL && r.check().equals("gui")));
    }

    @Test
    void reloadRefreshesClaimUpgradeConfig(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("messages.yml"), "");
        Files.writeString(tempDir.resolve("gui.yml"), "");
        YamlConfiguration config = new YamlConfiguration();
        config.set("claim-upgrades.enabled", true);
        config.set("claim-upgrades.currency", "xp");
        JavaPlugin plugin = mockPlugin();
        when(plugin.getDataFolder()).thenReturn(tempDir.toFile());
        when(plugin.getConfig()).thenReturn(config);
        ClaimChunkUpgradeService claimUpgradeService = new ClaimChunkUpgradeService(
            new ClaimUpgradeConfig(true, 500.0, 1.1, 10, "money", Material.DIAMOND, 1, List.of()),
            mock(dev.invisiblespiders.havenvault.plugin.claim.ClaimLimitService.class),
            Logger.getLogger("test")
        );

        VaultSuiteEntry entry = new VaultSuiteEntry(
            plugin,
            new AtomicReference<>(new YamlConfiguration()),
            new AtomicReference<>(mock(GuiSettings.class)),
            new AtomicReference<>(mock(ArmoryItemValidator.class)),
            new AtomicReference<>(mock(ItemBlacklist.class)),
            new AtomicReference<>(mock(UpgradeRegistry.class)),
            claimUpgradeService,
            null
        );

        assertTrue(entry.reload().succeeded());
        assertEquals("xp", claimUpgradeService.config().currency());
    }

    @Test
    void reloadAppliesConfiguredEconomyCurrencyId(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("messages.yml"), "");
        Files.writeString(tempDir.resolve("gui.yml"), "");
        YamlConfiguration config = new YamlConfiguration();
        config.set("bank.economy.currency-id", "money");
        JavaPlugin plugin = mockPlugin();
        when(plugin.getDataFolder()).thenReturn(tempDir.toFile());
        when(plugin.getConfig()).thenReturn(config);
        HavenEconomyService economy = mock(HavenEconomyService.class);

        VaultSuiteEntry entry = new VaultSuiteEntry(
            plugin,
            new AtomicReference<>(new YamlConfiguration()),
            new AtomicReference<>(mock(GuiSettings.class)),
            new AtomicReference<>(mock(ArmoryItemValidator.class)),
            new AtomicReference<>(mock(ItemBlacklist.class)),
            new AtomicReference<>(mock(UpgradeRegistry.class)),
            null,
            economy
        );

        assertTrue(entry.reload().succeeded());
        verify(economy).setMoneyCurrencyId("money");
    }

    private static VaultSuiteEntry entry() {
        AtomicReference<YamlConfiguration> messagesRef = new AtomicReference<>(new YamlConfiguration());
        AtomicReference<GuiSettings> guiRef = new AtomicReference<>(mock(GuiSettings.class));
        AtomicReference<ArmoryItemValidator> validatorRef = new AtomicReference<>(mock(ArmoryItemValidator.class));
        AtomicReference<ItemBlacklist> blacklistRef = new AtomicReference<>(mock(ItemBlacklist.class));
        AtomicReference<UpgradeRegistry> upgradeRef = new AtomicReference<>(mock(UpgradeRegistry.class));
        return new VaultSuiteEntry(mockPlugin(), messagesRef, guiRef, validatorRef, blacklistRef, upgradeRef, null, null);
    }

    private static JavaPlugin mockPlugin() {
        JavaPlugin plugin = mock(JavaPlugin.class);
        PluginMeta meta = mock(PluginMeta.class);
        when(meta.getVersion()).thenReturn("1.0.0");
        when(plugin.getPluginMeta()).thenReturn(meta);
        when(plugin.getConfig()).thenReturn(new YamlConfiguration());
        return plugin;
    }
}
