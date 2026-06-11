package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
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
    public void consume(Player player, HavenEconomyService economy) {
        if (economy == null || !economy.isMoneyAvailable()) return;
        economy.withdraw(player.getUniqueId(), amount.setScale(2, RoundingMode.HALF_UP).doubleValue());
    }

    @Override
    public String describe() {
        return amount.stripTrailingZeros().toPlainString() + " coins";
    }
}
