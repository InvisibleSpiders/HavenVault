package dev.invisiblespiders.havenvault.plugin.suite;

import dev.invisiblespiders.haven.api.model.SuiteHealthSeverity;
import dev.invisiblespiders.havenvault.plugin.armory.ArmoryItemValidator;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.storage.ItemBlacklist;
import io.papermc.paper.plugin.configuration.PluginMeta;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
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
        VaultSuiteEntry e = new VaultSuiteEntry(mockPlugin(), messagesRef, guiRef, validatorRef, blacklistRef, upgradeRef);
        assertTrue(e.health().stream()
            .anyMatch(r -> r.severity() == SuiteHealthSeverity.FAIL && r.check().equals("gui")));
    }

    private static VaultSuiteEntry entry() {
        AtomicReference<YamlConfiguration> messagesRef = new AtomicReference<>(new YamlConfiguration());
        AtomicReference<GuiSettings> guiRef = new AtomicReference<>(mock(GuiSettings.class));
        AtomicReference<ArmoryItemValidator> validatorRef = new AtomicReference<>(mock(ArmoryItemValidator.class));
        AtomicReference<ItemBlacklist> blacklistRef = new AtomicReference<>(mock(ItemBlacklist.class));
        AtomicReference<UpgradeRegistry> upgradeRef = new AtomicReference<>(mock(UpgradeRegistry.class));
        return new VaultSuiteEntry(mockPlugin(), messagesRef, guiRef, validatorRef, blacklistRef, upgradeRef);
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
