package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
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
    public VaultResult<Void> consume(Player player, HavenEconomyService economy) {
        if (!isMet(player, economy)) {
            return VaultResult.failure(VaultFailure.INSUFFICIENT_FUNDS, "Missing required items.");
        }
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
        return remaining == 0
            ? VaultResult.success()
            : VaultResult.failure(VaultFailure.INSUFFICIENT_FUNDS, "Missing required items.");
    }

    @Override
    public VaultResult<Void> refund(Player player, HavenEconomyService economy) {
        int remaining = amount;
        while (remaining > 0) {
            int stackAmount = Math.min(remaining, material.getMaxStackSize());
            player.getInventory().addItem(new ItemStack(material, stackAmount));
            remaining -= stackAmount;
        }
        return VaultResult.success();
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
