package dev.invisiblespiders.havenvault.plugin.serverbank.event;

import dev.invisiblespiders.havenvault.plugin.serverbank.vote.ServerBankVotingSettings;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

public final class ServerBankEventConfig {
    private final Map<String, ServerBankEventDefinition> events;

    private ServerBankEventConfig(Map<String, ServerBankEventDefinition> events) {
        this.events = Map.copyOf(events);
    }

    public static ServerBankEventConfig from(FileConfiguration config, Logger logger) {
        ConfigurationSection section = config.getConfigurationSection("server-bank.events");
        if (section == null) return new ServerBankEventConfig(Map.of());
        Map<String, ServerBankEventDefinition> parsed = new LinkedHashMap<>();
        for (String id : section.getKeys(false)) {
            ConfigurationSection eventSection = section.getConfigurationSection(id);
            if (eventSection == null || !eventSection.getBoolean("enabled", true)) continue;
            parseEvent(id, eventSection, logger).ifPresent(event -> parsed.put(id, event));
        }
        return new ServerBankEventConfig(parsed);
    }

    public List<ServerBankEventDefinition> enabledEvents() {
        return List.copyOf(events.values());
    }

    public Optional<ServerBankEventDefinition> event(String id) {
        return Optional.ofNullable(events.get(id));
    }

    private static Optional<ServerBankEventDefinition> parseEvent(
        String id,
        ConfigurationSection section,
        Logger logger
    ) {
        Optional<ServerBankEventCost> cost = parseCost(section.getConfigurationSection("cost"));
        List<ServerBankEventAction> actions = parseActions(section.getMapList("actions"));
        if (cost.isEmpty() || actions.isEmpty()) {
            if (logger != null) logger.warning("Skipping invalid server-bank event: " + id);
            return Optional.empty();
        }
        return Optional.of(new ServerBankEventDefinition(
            id,
            section.getString("display-name", id),
            section.getString("summary", ""),
            cost.orElseThrow(),
            actions
        ));
    }

    private static Optional<ServerBankEventCost> parseCost(ConfigurationSection section) {
        if (section == null) return Optional.empty();
        String type = normalize(section.getString("type", "fixed"));
        try {
            if (type.equals("FIXED")) {
                BigDecimal amount = new BigDecimal(section.getString("amount", "0"));
                return amount.compareTo(BigDecimal.ZERO) > 0
                    ? Optional.of(ServerBankEventCost.fixed(amount))
                    : Optional.empty();
            }
            if (type.equals("RANGE")) {
                BigDecimal min = new BigDecimal(section.getString("min", "0"));
                BigDecimal max = new BigDecimal(section.getString("max", "0"));
                return min.compareTo(BigDecimal.ZERO) > 0 && max.compareTo(min) >= 0
                    ? Optional.of(ServerBankEventCost.range(min, max))
                    : Optional.empty();
            }
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
        return Optional.empty();
    }

    private static List<ServerBankEventAction> parseActions(List<Map<?, ?>> rawActions) {
        List<ServerBankEventAction> actions = new ArrayList<>();
        for (Map<?, ?> raw : rawActions) {
            Optional<ServerBankEventAction> action = parseAction(raw);
            if (action.isEmpty()) return List.of();
            actions.add(action.orElseThrow());
        }
        return List.copyOf(actions);
    }

    private static Optional<ServerBankEventAction> parseAction(Map<?, ?> raw) {
        Object rawType = raw.get("type");
        String typeName = normalize(rawType == null ? "" : String.valueOf(rawType));
        ServerBankEventAction.Type type;
        try {
            type = ServerBankEventAction.Type.valueOf(typeName);
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
        return Optional.of(new ServerBankEventAction(
            type,
            string(raw, "target", defaultTarget(type)),
            strings(raw.get("messages")),
            strings(raw.get("commands")),
            decimal(raw.get("amount")),
            material(raw.get("material")),
            integer(raw.get("amount"), 1),
            duration(raw.get("duration")),
            bool(raw.get("queue-offline-voters"), false)
        ));
    }

    private static String defaultTarget(ServerBankEventAction.Type type) {
        return type == ServerBankEventAction.Type.CONSOLE_COMMAND ? "eligible-online" : "eligible-voters-and-online";
    }

    private static String string(Map<?, ?> raw, String key, String fallback) {
        Object value = raw.get(key);
        return value instanceof String string && !string.isBlank() ? string : fallback;
    }

    private static List<String> strings(Object value) {
        if (!(value instanceof List<?> list)) return List.of();
        return list.stream().map(String::valueOf).toList();
    }

    private static Optional<BigDecimal> decimal(Object value) {
        if (value == null) return Optional.empty();
        try {
            return Optional.of(new BigDecimal(String.valueOf(value)));
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
    }

    private static Optional<Material> material(Object value) {
        if (value == null) return Optional.empty();
        return Optional.ofNullable(Material.matchMaterial(String.valueOf(value)));
    }

    private static int integer(Object value, int fallback) {
        if (value == null) return fallback;
        try {
            return Math.max(1, Integer.parseInt(String.valueOf(value)));
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private static Optional<Duration> duration(Object value) {
        if (value == null) return Optional.empty();
        return Optional.of(ServerBankVotingSettings.parseDuration(String.valueOf(value), Duration.ZERO));
    }

    private static boolean bool(Object value, boolean fallback) {
        return value == null ? fallback : Boolean.parseBoolean(String.valueOf(value));
    }

    private static String normalize(String raw) {
        return raw == null ? "" : raw.trim().replace('-', '_').toUpperCase(Locale.ROOT);
    }
}
