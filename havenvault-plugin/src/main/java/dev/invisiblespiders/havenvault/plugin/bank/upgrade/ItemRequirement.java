package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class ItemRequirement implements UpgradeRequirement {

    private final Material material;
    private final int amount;

    public ItemRequirement(Material material, int amount) {
        this.material = material;
        this.amount = amount;
    }

    @Override
    public boolean isMet(Player player, HavenEconomyService economy) {
        return countInInventory(player) >= amount;
    }

    @Override
    public void consume(Player player, HavenEconomyService economy) {
        int remaining = amount;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item == null || item.getType() != material) continue;
            if (item.getAmount() <= remaining) {
                remaining -= item.getAmount();
                player.getInventory().remove(item);
            } else {
                item.setAmount(item.getAmount() - remaining);
                remaining = 0;
            }
            if (remaining == 0) break;
        }
    }

    @Override
    public String describe() {
        return amount + "x " + material.name().toLowerCase().replace('_', ' ');
    }

    private int countInInventory(Player player) {
        int total = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item != null && item.getType() == material) total += item.getAmount();
        }
        return total;
    }
}
