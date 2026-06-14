package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

public final class UpgradeRegistry {

    private final Map<String, UpgradeDefinition> byId;

    private UpgradeRegistry(Map<String, UpgradeDefinition> byId) {
        this.byId = Collections.unmodifiableMap(byId);
    }

    public static UpgradeRegistry from(ConfigurationSection config, Logger log) {
        Map<String, UpgradeDefinition> map = new LinkedHashMap<>();
        if (config == null) return new UpgradeRegistry(map);

        ConfigurationSection section = config.getConfigurationSection("upgrades");
        if (section == null) return new UpgradeRegistry(map);

        for (String id : section.getKeys(false)) {
            ConfigurationSection def = section.getConfigurationSection(id);
            if (def == null) continue;
            try {
                int maxArmorySlots = Math.max(1, config.getInt("armory.max-sets", 9));
                map.put(id, parseDefinition(id, def, maxArmorySlots));
            } catch (Exception e) {
                log.warning("Skipping invalid upgrade '" + id + "': " + e.getMessage());
            }
        }
        return new UpgradeRegistry(map);
    }

    public List<UpgradeDefinition> all() {
        return List.copyOf(byId.values());
    }

    public UpgradeDefinition find(String id) {
        return byId.get(id);
    }

    private static UpgradeDefinition parseDefinition(String id, ConfigurationSection def, int maxArmorySlots) {
        String displayName = def.getString("display-name", id);
        String description = def.getString("description", "");
        List<UpgradeRequirement> requirements = parseRequirements(def);
        List<UpgradeEffect> effects = parseEffects(def, maxArmorySlots);
        return new UpgradeDefinition(id, displayName, description, requirements, effects);
    }

    private static List<UpgradeRequirement> parseRequirements(ConfigurationSection def) {
        List<?> list = def.getList("requirements");
        if (list == null) return List.of();
        List<UpgradeRequirement> result = new ArrayList<>();
        for (Object entry : list) {
            if (!(entry instanceof Map<?, ?> raw)) continue;
            String type = String.valueOf(raw.get("type"));
            result.add(switch (type) {
                case "money" -> new MoneyRequirement(
                    new BigDecimal(String.valueOf(raw.get("amount"))));
                case "items" -> new ItemRequirement(
                    Material.matchMaterial(String.valueOf(raw.get("material"))),
                    Integer.parseInt(String.valueOf(raw.get("amount"))));
                case "exp" -> new ExpRequirement(
                    Integer.parseInt(String.valueOf(raw.get("levels"))));
                default -> throw new IllegalArgumentException("unknown requirement type: " + type);
            });
        }
        return List.copyOf(result);
    }

    private static List<UpgradeEffect> parseEffects(ConfigurationSection def, int maxArmorySlots) {
        List<?> list = def.getList("effects");
        if (list == null) return List.of();
        List<UpgradeEffect> result = new ArrayList<>();
        for (Object entry : list) {
            if (!(entry instanceof Map<?, ?> raw)) continue;
            String type = String.valueOf(raw.get("type"));
            result.add(switch (type) {
                case "bank-cap-increase" -> new BankCapIncreaseEffect(
                    new BigDecimal(String.valueOf(raw.get("amount"))));
                case "storage-slots" -> new StorageSlotsEffect(
                    Integer.parseInt(String.valueOf(raw.get("count"))));
                case "armory-slots" -> new ArmorySlotsEffect(
                    Integer.parseInt(String.valueOf(raw.get("count"))),
                    maxArmorySlots);
                default -> throw new IllegalArgumentException("unknown effect type: " + type);
            });
        }
        return List.copyOf(result);
    }
}
