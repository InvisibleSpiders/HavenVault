package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import org.bukkit.entity.Player;

public interface UpgradeRequirement {
    boolean isMet(Player player, HavenEconomyService economy);

    void consume(Player player, HavenEconomyService economy);

    String describe();
}
