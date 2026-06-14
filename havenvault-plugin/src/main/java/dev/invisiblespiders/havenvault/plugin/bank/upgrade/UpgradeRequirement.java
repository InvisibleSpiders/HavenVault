package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import org.bukkit.entity.Player;

public interface UpgradeRequirement {
    boolean isMet(Player player, HavenEconomyService economy);

    VaultResult<Void> consume(Player player, HavenEconomyService economy);

    default VaultResult<Void> refund(Player player, HavenEconomyService economy) {
        return VaultResult.success();
    }

    String describe();
}
