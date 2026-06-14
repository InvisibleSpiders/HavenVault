package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import org.bukkit.entity.Player;

public final class ExpRequirement implements UpgradeRequirement {

    private final int levels;

    public ExpRequirement(int levels) {
        this.levels = levels;
    }

    @Override
    public boolean isMet(Player player, HavenEconomyService economy) {
        return player.getLevel() >= levels;
    }

    @Override
    public VaultResult<Void> consume(Player player, HavenEconomyService economy) {
        if (!isMet(player, economy)) {
            return VaultResult.failure(VaultFailure.INSUFFICIENT_FUNDS, "Missing required XP levels.");
        }
        player.setLevel(player.getLevel() - levels);
        return VaultResult.success();
    }

    @Override
    public VaultResult<Void> refund(Player player, HavenEconomyService economy) {
        player.setLevel(player.getLevel() + levels);
        return VaultResult.success();
    }

    @Override
    public String describe() {
        return levels + " XP level" + (levels == 1 ? "" : "s");
    }
}
