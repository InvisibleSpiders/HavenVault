package dev.invisiblespiders.havenvault.plugin.command;

import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.menu.StorageMenu;
import java.util.function.Supplier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class StorageCommand implements CommandExecutor {

    private final HavenVaultStorageService storageService;
    private final Supplier<GuiSettings.StorageGui> gui;

    public StorageCommand(HavenVaultStorageService storageService, Supplier<GuiSettings.StorageGui> gui) {
        this.storageService = storageService;
        this.gui = gui;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cThis command can only be used by players.");
            return true;
        }
        if (!player.hasPermission("havenvault.storage")) {
            player.sendMessage("§cYou do not have permission to use storage.");
            return true;
        }
        StorageMenu.open(player, storageService, 0, gui.get());
        return true;
    }
}
