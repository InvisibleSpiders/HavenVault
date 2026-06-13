package dev.invisiblespiders.havenvault.plugin.claim;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

public record ClaimUpgradeConfig(
    boolean enabled,
    double baseCost,
    double costMultiplier,
    int defaultLimit,
    String currency,
    Material itemMaterial,
    int itemAmount,
    List<BulkOption> bulkOptions
) {
    public record BulkOption(int chunks, double discount) {}

    public static ClaimUpgradeConfig from(ConfigurationSection root) {
        ConfigurationSection sec = root.getConfigurationSection("claim-upgrades");
        if (sec == null) return disabled();
        if (!sec.getBoolean("enabled", false)) return disabled();

        double baseCost = sec.getDouble("base-cost", 500.0);
        double costMultiplier = sec.getDouble("cost-multiplier", 1.1);
        int defaultLimit = sec.getInt("default-limit", 10);
        String currency = sec.getString("currency", "money");

        Material itemMaterial = Material.DIAMOND;
        int itemAmount = 1;
        ConfigurationSection itemSec = sec.getConfigurationSection("item-currency");
        if (itemSec != null) {
            String mat = itemSec.getString("material", "DIAMOND");
            Material parsed = Material.matchMaterial(mat);
            if (parsed != null) itemMaterial = parsed;
            itemAmount = itemSec.getInt("amount", 1);
        }

        List<BulkOption> bulkOptions = new ArrayList<>();
        List<?> rawOptions = sec.getList("bulk-options");
        if (rawOptions != null) {
            for (Object raw : rawOptions) {
                if (!(raw instanceof Map)) continue;
                @SuppressWarnings("unchecked")
                Map<Object, Object> map = (Map<Object, Object>) raw;
                int chunks = Integer.parseInt(String.valueOf(map.getOrDefault("chunks", "1")));
                double discount = Double.parseDouble(String.valueOf(map.getOrDefault("discount", "0")));
                bulkOptions.add(new BulkOption(chunks, discount));
            }
        }
        return new ClaimUpgradeConfig(true, baseCost, costMultiplier, defaultLimit,
            currency, itemMaterial, itemAmount, List.copyOf(bulkOptions));
    }

    private static ClaimUpgradeConfig disabled() {
        return new ClaimUpgradeConfig(false, 500.0, 1.1, 10, "money",
            Material.DIAMOND, 1, List.of());
    }
}
