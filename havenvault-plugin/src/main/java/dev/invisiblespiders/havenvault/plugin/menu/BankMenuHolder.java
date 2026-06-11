package dev.invisiblespiders.havenvault.plugin.menu;

import java.util.Objects;
import java.util.UUID;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class BankMenuHolder implements InventoryHolder {

    private final UUID playerId;
    private Inventory inventory;

    public BankMenuHolder(UUID playerId) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
    }

    public UUID playerId() { return playerId; }

    @Override
    public Inventory getInventory() { return inventory; }

    void setInventory(Inventory inventory) {
        this.inventory = Objects.requireNonNull(inventory, "inventory");
    }
}
