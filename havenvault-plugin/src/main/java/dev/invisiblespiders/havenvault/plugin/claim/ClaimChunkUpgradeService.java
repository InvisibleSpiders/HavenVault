package dev.invisiblespiders.havenvault.plugin.claim;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class ClaimChunkUpgradeService {

    private volatile ClaimUpgradeConfig config;
    private final ClaimLimitService limitService;
    private final Logger log;

    public ClaimChunkUpgradeService(ClaimUpgradeConfig config,
                                    ClaimLimitService limitService,
                                    Logger log) {
        this.config = Objects.requireNonNull(config, "config");
        this.limitService = limitService; // nullable — null means LandClaims absent
        this.log = Objects.requireNonNull(log, "log");
    }

    public boolean isAvailable() {
        return config.enabled() && limitService != null;
    }

    public ClaimUpgradeConfig config() {
        return config;
    }

    public void reload(ClaimUpgradeConfig newConfig) {
        this.config = Objects.requireNonNull(newConfig, "newConfig");
    }

    public int getCurrentLimit(UUID playerId) {
        return limitService != null ? limitService.getLimit(playerId) : config.defaultLimit();
    }

    /**
     * Pure pricing formula. No side effects.
     * cost(L, n) = sum_{i=0}^{n-1} [ baseCost * multiplier^(L - D + i) ] * (1 - discount)
     */
    public static double computeCost(double baseCost, double costMultiplier,
                                     int currentLimit, int defaultLimit,
                                     int chunks, double discount) {
        double total = 0.0;
        for (int i = 0; i < chunks; i++) {
            total += baseCost * Math.pow(costMultiplier, currentLimit - defaultLimit + i);
        }
        return total * (1.0 - discount);
    }

    public double computeCostForPlayer(int currentLimit, int chunks, double discount) {
        return computeCost(config.baseCost(), config.costMultiplier(),
            currentLimit, config.defaultLimit(), chunks, discount);
    }

    public PurchaseResult purchase(Player player, HavenEconomyService economy,
                                   int chunks, double discount) {
        if (!isAvailable()) {
            return PurchaseResult.failure("Claim upgrades are not available.");
        }
        UUID playerId = player.getUniqueId();
        int currentLimit = limitService.getLimit(playerId);
        double cost = computeCostForPlayer(currentLimit, chunks, discount);

        if (!canAfford(player, economy, cost, chunks)) {
            return PurchaseResult.failure("You cannot afford this upgrade.");
        }

        try {
            if (!deduct(player, economy, cost, chunks)) {
                return PurchaseResult.failure("Payment failed. Please try again.");
            }
        } catch (RuntimeException e) {
            log.warning("Payment failed for claim chunk upgrade for " + playerId + ": " + e.getMessage());
            return PurchaseResult.failure("Payment failed. Please try again.");
        }

        try {
            new ClaimChunkLimitEffect(limitService, chunks).apply(playerId, null, null);
        } catch (Exception e) {
            refund(player, economy, cost, chunks);
            log.warning("addChunks failed for " + playerId + " after payment: " + e.getMessage());
            return PurchaseResult.failure("Upgrade failed. Contact an admin.");
        }

        int newLimit = limitService.getLimit(playerId);
        return PurchaseResult.success(newLimit, cost);
    }

    private boolean canAfford(Player player, HavenEconomyService economy,
                               double cost, int chunks) {
        return switch (config.currency()) {
            case "money" -> economy != null && economy.isMoneyAvailable()
                && economy.has(player.getUniqueId(), roundMoney(cost));
            case "xp" -> player.getLevel() >= (int) Math.ceil(cost);
            case "item" -> countItems(player, config.itemMaterial())
                >= config.itemAmount() * chunks;
            default -> false;
        };
    }

    private boolean deduct(Player player, HavenEconomyService economy,
                           double cost, int chunks) {
        return switch (config.currency()) {
            case "money" -> economy.withdraw(player.getUniqueId(), roundMoney(cost));
            case "xp" -> {
                player.setLevel(player.getLevel() - (int) Math.ceil(cost));
                yield true;
            }
            case "item" -> {
                consumeItems(player, config.itemMaterial(), config.itemAmount() * chunks);
                yield true;
            }
            default -> false;
        };
    }

    public boolean canAfford(Player player, HavenEconomyService economy,
                             int chunks, double discount) {
        if (!isAvailable()) {
            return false;
        }
        int currentLimit = limitService.getLimit(player.getUniqueId());
        double cost = computeCostForPlayer(currentLimit, chunks, discount);
        return canAfford(player, economy, cost, chunks);
    }

    private void refund(Player player, HavenEconomyService economy,
                        double cost, int chunks) {
        try {
            switch (config.currency()) {
                case "money" -> economy.deposit(player.getUniqueId(), roundMoney(cost));
                case "xp" -> player.setLevel(player.getLevel() + (int) Math.ceil(cost));
                case "item" -> {
                    ItemStack refundStack = new ItemStack(config.itemMaterial(),
                        config.itemAmount() * chunks);
                    player.getInventory().addItem(refundStack).values()
                        .forEach(overflow ->
                            player.getWorld().dropItemNaturally(player.getLocation(), overflow));
                }
            }
        } catch (Exception e) {
            log.warning("Refund failed for " + player.getUniqueId() + ": " + e.getMessage());
        }
    }

    private static double roundMoney(double amount) {
        return BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private static int countItems(Player player, org.bukkit.Material material) {
        int total = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item != null && item.getType() == material) total += item.getAmount();
        }
        return total;
    }

    private static void consumeItems(Player player, org.bukkit.Material material, int amount) {
        int remaining = amount;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item == null || item.getType() != material || remaining <= 0) continue;
            if (item.getAmount() <= remaining) {
                remaining -= item.getAmount();
                player.getInventory().remove(item);
            } else {
                item.setAmount(item.getAmount() - remaining);
                remaining = 0;
            }
        }
    }
}
