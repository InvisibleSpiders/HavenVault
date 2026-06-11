package dev.invisiblespiders.havenvault.plugin.menu;

import java.util.Objects;
import java.util.UUID;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class StorageMenuHolder implements InventoryHolder {

    private final UUID playerId;
    private final int page;
    private Inventory inventory;

    public StorageMenuHolder(UUID playerId, int page) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.page = page;
    }

    public UUID playerId() { return playerId; }
    public int page() { return page; }

    @Override
    public Inventory getInventory() { return inventory; }

    void setInventory(Inventory inventory) {
        this.inventory = Objects.requireNonNull(inventory, "inventory");
    }
}
