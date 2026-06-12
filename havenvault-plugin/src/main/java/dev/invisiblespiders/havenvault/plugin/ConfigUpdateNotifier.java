package dev.invisiblespiders.havenvault.plugin;

import dev.invisiblespiders.havenvault.plugin.text.Messages;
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

    private final Messages messages;
    private boolean sent = false;

    ConfigUpdateNotifier(Messages messages) {
        this.messages = messages;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (sent) return;
        Player player = event.getPlayer();
        if (player.hasPermission("havenvault.admin")) {
            messages.send(player, "admin.config-updated",
                "&6[HavenVault] &eNew configuration entries were added on this update. Review config.yml, messages.yml, and gui.yml for new options.");
            sent = true;
            HandlerList.unregisterAll(this);
        }
    }
}
