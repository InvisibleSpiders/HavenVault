package dev.invisiblespiders.havenvault.plugin.text;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Objects;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

public final class TextFormatter {

    @FunctionalInterface
    public interface PlaceholderResolver {
        String resolve(Player viewer, String text);
    }

    private final PlaceholderResolver placeholderResolver;

    public TextFormatter() {
        this(PlaceholderApiResolver.INSTANCE);
    }

    public TextFormatter(PlaceholderResolver placeholderResolver) {
        this.placeholderResolver = Objects.requireNonNull(placeholderResolver, "placeholderResolver");
    }

    public static TextFormatter noop() {
        return new TextFormatter((viewer, text) -> text);
    }

    public String render(Player viewer, String template, Map<String, String> vars) {
        String resolved = replace(template == null ? "" : template, vars);
        if (viewer != null) {
            resolved = placeholderResolver.resolve(viewer, resolved);
        }
        return ChatColor.translateAlternateColorCodes('&', resolved);
    }

    public Component component(Player viewer, String template, Map<String, String> vars) {
        return LegacyComponentSerializer.legacySection()
            .deserialize(render(viewer, template, vars));
    }

    static String replace(String text, Map<String, String> vars) {
        String result = text;
        for (var entry : vars.entrySet()) {
            result = result.replace("{" + entry.getKey() + "}", entry.getValue());
        }
        return result;
    }

    private enum PlaceholderApiResolver implements PlaceholderResolver {
        INSTANCE;

        private volatile Method setPlaceholders;
        private volatile boolean unavailable;

        @Override
        public String resolve(Player viewer, String text) {
            if (unavailable) return text;
            try {
                Method method = setPlaceholders;
                if (method == null) {
                    method = Class.forName("me.clip.placeholderapi.PlaceholderAPI")
                        .getMethod("setPlaceholders", OfflinePlayer.class, String.class);
                    setPlaceholders = method;
                }
                Object resolved = method.invoke(null, viewer, text);
                return resolved instanceof String value ? value : text;
            } catch (ClassNotFoundException | NoSuchMethodException e) {
                unavailable = true;
                return text;
            } catch (IllegalAccessException | InvocationTargetException e) {
                return text;
            }
        }
    }
}
