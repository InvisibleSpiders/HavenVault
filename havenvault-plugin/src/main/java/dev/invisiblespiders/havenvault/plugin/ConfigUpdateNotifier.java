package dev.invisiblespiders.havenvault.plugin;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Fires once after a plugin update that added new config defaults.
 * Sends the configured message to the first admin who joins, then unregisters itself.
 */
final class ConfigUpdateNotifier implements Listener {

    private final String message;
    private boolean sent = false;

    ConfigUpdateNotifier(String message) {
        this.message = ChatColor.translateAlternateColorCodes('&', message);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (sent) return;
        Player player = event.getPlayer();
        if (player.hasPermission("havenvault.admin")) {
            player.sendMessage(message);
            sent = true;
            HandlerList.unregisterAll(this);
        }
    }
}
