package dev.invisiblespiders.havenvault.api.service;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import dev.invisiblespiders.havenvault.api.model.StorageSlotView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import java.util.List;
import java.util.UUID;
import org.bukkit.inventory.ItemStack;

public interface HavenVaultStorageService {
    List<StorageSlotView> slots(UUID playerId);

    VaultResult<Void> setSlotCount(UUID playerId, int slots);

    VaultResult<Void> addSlots(UUID playerId, int amount);

    VaultResult<Void> removeSlots(UUID playerId, int amount, boolean force);

    VaultResult<Void> setSlotCapacity(UUID playerId, int slotIndex, Capacity capacity);

    /** Deposits item.getAmount() items into slot. Returns actual items deposited. */
    VaultResult<Long> deposit(UUID playerId, int slotIndex, ItemStack item);

    /**
     * Withdraws up to requestedAmount items from slot. Returns the ItemStack with the actual
     * withdrawn amount, deserialized from stored item identity.
     */
    VaultResult<ItemStack> withdraw(UUID playerId, int slotIndex, long requestedAmount);
}
