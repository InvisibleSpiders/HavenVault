package dev.invisiblespiders.havenvault.api.service;

import dev.invisiblespiders.havenvault.api.model.ArmorySetView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import java.util.List;
import java.util.UUID;
import org.bukkit.inventory.ItemStack;

public interface HavenVaultArmoryService {
    List<ArmorySetView> sets(UUID playerId);

    VaultResult<Void> setSlotCount(UUID playerId, int slots);

    VaultResult<Void> addSlots(UUID playerId, int amount);

    VaultResult<Void> removeSlots(UUID playerId, int amount, boolean force);

    VaultResult<ArmorySetView> rename(UUID playerId, int slotIndex, String name);

    VaultResult<ArmorySetView> saveSet(UUID playerId, int slotIndex, String name, ItemStack[] equipment);

    VaultResult<ItemStack[]> loadEquipment(UUID playerId, int slotIndex);

    VaultResult<ArmorySetView> clearSet(UUID playerId, int slotIndex);
}
