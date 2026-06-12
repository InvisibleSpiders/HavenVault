package dev.invisiblespiders.havenvault.plugin.text;

import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

public final class Messages {

    private final Supplier<FileConfiguration> config;
    private final TextFormatter formatter;

    public Messages(Supplier<FileConfiguration> config, TextFormatter formatter) {
        this.config = Objects.requireNonNull(config, "config");
        this.formatter = Objects.requireNonNull(formatter, "formatter");
    }

    public String render(CommandSender recipient, String path, String fallback) {
        return render(recipient, path, fallback, Map.of());
    }

    public String render(CommandSender recipient, String path, String fallback, Map<String, String> vars) {
        return formatter.render(player(recipient), template(path, fallback), vars);
    }

    public Component component(Player player, String path, String fallback) {
        return component(player, path, fallback, Map.of());
    }

    public Component component(Player player, String path, String fallback, Map<String, String> vars) {
        return formatter.component(player, template(path, fallback), vars);
    }

    public Component component(String path, String fallback, Map<String, String> vars) {
        return formatter.component(null, template(path, fallback), vars);
    }

    public void send(CommandSender recipient, String path, String fallback) {
        send(recipient, path, fallback, Map.of());
    }

    public void send(CommandSender recipient, String path, String fallback, Map<String, String> vars) {
        recipient.sendMessage(render(recipient, path, fallback, vars));
    }

    public void sendComponent(Player player, String path, String fallback) {
        sendComponent(player, path, fallback, Map.of());
    }

    public void sendComponent(Player player, String path, String fallback, Map<String, String> vars) {
        player.sendMessage(component(player, path, fallback, vars));
    }

    private String template(String path, String fallback) {
        return config.get().getString(path, fallback);
    }

    private static Player player(CommandSender sender) {
        return sender instanceof Player player ? player : null;
    }
}
