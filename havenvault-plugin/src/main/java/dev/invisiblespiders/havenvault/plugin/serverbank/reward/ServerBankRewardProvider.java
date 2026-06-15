package dev.invisiblespiders.havenvault.plugin.serverbank.reward;

import dev.invisiblespiders.haven.api.reward.RewardClaimResult;
import dev.invisiblespiders.haven.api.reward.RewardDefinition;
import dev.invisiblespiders.haven.api.reward.RewardHandler;
import dev.invisiblespiders.haven.api.reward.RewardProvider;
import dev.invisiblespiders.haven.api.reward.RewardRecord;
import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class ServerBankRewardProvider implements RewardProvider {
    public static final String ID = "havenvault";
    public static final String MONEY_REWARD = "server-bank-money";
    public static final String ITEM_REWARD = "server-bank-items";

    private final HavenEconomyService economy;
    private final Logger logger;
    private final RewardHandler moneyHandler = new MoneyRewardHandler();
    private final RewardHandler itemHandler = new ItemRewardHandler();

    public ServerBankRewardProvider(HavenEconomyService economy, Logger logger) {
        this.economy = economy;
        this.logger = logger == null ? Logger.getAnonymousLogger() : logger;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "HavenVault";
    }

    @Override
    public List<RewardDefinition> rewards() {
        return List.of(
            new RewardDefinition(ID, MONEY_REWARD, "Server Bank Money Reward", Map.of()),
            new RewardDefinition(ID, ITEM_REWARD, "Server Bank Item Reward", Map.of())
        );
    }

    @Override
    public Optional<RewardHandler> handler(String rewardType) {
        return switch (rewardType) {
            case MONEY_REWARD -> Optional.of(moneyHandler);
            case ITEM_REWARD -> Optional.of(itemHandler);
            default -> Optional.empty();
        };
    }

    private final class MoneyRewardHandler implements RewardHandler {
        @Override
        public String rewardType() {
            return MONEY_REWARD;
        }

        @Override
        public RewardClaimResult claim(Player player, RewardRecord reward) {
            Objects.requireNonNull(player, "player");
            BigDecimal amount = parsePositiveDecimal(reward.payload().get("amount")).orElse(null);
            if (amount == null) {
                return RewardClaimResult.failure("invalid-reward", "Reward amount is invalid.");
            }
            if (economy == null || !economy.isMoneyAvailable()) {
                return RewardClaimResult.failure("economy-unavailable", "Economy is not available.");
            }
            boolean deposited = economy.deposit(player.getUniqueId(), amount.setScale(2, RoundingMode.HALF_UP).doubleValue());
            if (!deposited) {
                return RewardClaimResult.failure("economy-unavailable", "Economy payout failed.");
            }
            return RewardClaimResult.success("Claimed server bank money reward.");
        }
    }

    private final class ItemRewardHandler implements RewardHandler {
        @Override
        public String rewardType() {
            return ITEM_REWARD;
        }

        @Override
        public RewardClaimResult claim(Player player, RewardRecord reward) {
            Objects.requireNonNull(player, "player");
            Material material = parseMaterial(reward.payload().get("material")).orElse(null);
            int amount = parsePositiveInt(reward.payload().get("amount")).orElse(0);
            if (material == null || amount <= 0) {
                return RewardClaimResult.failure("invalid-reward", "Reward item is invalid.");
            }

            Map<Integer, ItemStack> leftovers = player.getInventory().addItem(new ItemStack(material, amount));
            for (ItemStack leftover : leftovers.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
            if (!leftovers.isEmpty()) {
                logger.fine("Dropped overflow server-bank reward items for " + player.getUniqueId());
            }
            return RewardClaimResult.success("Claimed server bank item reward.");
        }
    }

    private static Optional<BigDecimal> parsePositiveDecimal(String raw) {
        if (raw == null || raw.isBlank()) return Optional.empty();
        try {
            BigDecimal value = new BigDecimal(raw.trim());
            return value.compareTo(BigDecimal.ZERO) > 0 ? Optional.of(value) : Optional.empty();
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static Optional<Integer> parsePositiveInt(String raw) {
        if (raw == null || raw.isBlank()) return Optional.empty();
        try {
            int value = Integer.parseInt(raw.trim());
            return value > 0 ? Optional.of(value) : Optional.empty();
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static Optional<Material> parseMaterial(String raw) {
        if (raw == null || raw.isBlank()) return Optional.empty();
        Material material = Material.matchMaterial(raw.trim());
        return material == null || !material.isItem() ? Optional.empty() : Optional.of(material);
    }
}
