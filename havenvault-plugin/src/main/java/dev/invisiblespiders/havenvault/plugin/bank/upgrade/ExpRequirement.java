package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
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
    public void consume(Player player, HavenEconomyService economy) {
        player.setLevel(player.getLevel() - levels);
    }

    @Override
    public String describe() {
        return levels + " XP level" + (levels == 1 ? "" : "s");
    }
}
