package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.bukkit.entity.Player;

public final class MoneyRequirement implements UpgradeRequirement {

    private final BigDecimal amount;

    public MoneyRequirement(BigDecimal amount) {
        this.amount = amount;
    }

    @Override
    public boolean isMet(Player player, HavenEconomyService economy) {
        if (economy == null || !economy.isMoneyAvailable()) return false;
        return economy.has(player.getUniqueId(), amount.setScale(2, RoundingMode.HALF_UP).doubleValue());
    }

    @Override
    public VaultResult<Void> consume(Player player, HavenEconomyService economy) {
        if (economy == null || !economy.isMoneyAvailable()) {
            return VaultResult.failure(VaultFailure.ECONOMY_UNAVAILABLE, "Economy is unavailable.");
        }
        boolean withdrawn = economy.withdraw(player.getUniqueId(), roundedAmount());
        if (!withdrawn) {
            return VaultResult.failure(VaultFailure.INSUFFICIENT_FUNDS, "Insufficient funds.");
        }
        return VaultResult.success();
    }

    @Override
    public VaultResult<Void> refund(Player player, HavenEconomyService economy) {
        if (economy == null || !economy.isMoneyAvailable()) {
            return VaultResult.failure(VaultFailure.ECONOMY_UNAVAILABLE, "Economy is unavailable.");
        }
        boolean deposited = economy.deposit(player.getUniqueId(), roundedAmount());
        if (!deposited) {
            return VaultResult.failure(VaultFailure.ECONOMY_UNAVAILABLE, "Refund failed.");
        }
        return VaultResult.success();
    }

    @Override
    public String describe() {
        return amount.stripTrailingZeros().toPlainString();
    }

    private double roundedAmount() {
        return amount.setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
