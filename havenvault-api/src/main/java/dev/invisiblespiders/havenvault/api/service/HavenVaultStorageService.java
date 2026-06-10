package dev.invisiblespiders.havenvault.api.service;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import dev.invisiblespiders.havenvault.api.model.StorageSlotView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import java.util.List;
import java.util.UUID;

public interface HavenVaultStorageService {
    List<StorageSlotView> slots(UUID playerId);

    VaultResult<Void> setSlotCount(UUID playerId, int slots);

    VaultResult<Void> addSlots(UUID playerId, int amount);

    VaultResult<Void> removeSlots(UUID playerId, int amount, boolean force);

    VaultResult<Void> setSlotCapacity(UUID playerId, int slotIndex, Capacity capacity);
}
