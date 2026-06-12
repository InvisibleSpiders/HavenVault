package dev.invisiblespiders.havenvault.plugin.command;

import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.menu.StorageMenu;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import java.util.function.Supplier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class StorageCommand implements CommandExecutor {

    private final HavenVaultStorageService storageService;
    private final Supplier<GuiSettings.StorageGui> gui;
    private final Messages messages;

    public StorageCommand(
        HavenVaultStorageService storageService,
        Supplier<GuiSettings.StorageGui> gui,
        Messages messages
    ) {
        this.storageService = storageService;
        this.gui = gui;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player.players-only", "&cThis command can only be used by players.");
            return true;
        }
        if (!player.hasPermission("havenvault.storage")) {
            messages.send(player, "player.no-permission", "&cYou do not have permission to use that HavenVault feature.");
            return true;
        }
        StorageMenu.open(player, storageService, 0, gui.get());
        return true;
    }
}
