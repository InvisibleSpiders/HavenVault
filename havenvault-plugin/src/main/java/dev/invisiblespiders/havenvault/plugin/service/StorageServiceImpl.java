package dev.invisiblespiders.havenvault.plugin.service;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import dev.invisiblespiders.havenvault.api.model.StorageSlotView;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import java.util.List;
import java.util.UUID;

public final class StorageServiceImpl implements HavenVaultStorageService {
    private static final String PERSISTENCE_NOT_INITIALIZED =
        "Storage persistence is not initialized.";

    @Override
    public List<StorageSlotView> slots(UUID playerId) {
        return List.of();
    }

    @Override
    public VaultResult<Void> setSlotCount(UUID playerId, int slots) {
        return persistenceFailure();
    }

    @Override
    public VaultResult<Void> addSlots(UUID playerId, int amount) {
        return persistenceFailure();
    }

    @Override
    public VaultResult<Void> removeSlots(UUID playerId, int amount, boolean force) {
        return persistenceFailure();
    }

    @Override
    public VaultResult<Void> setSlotCapacity(UUID playerId, int slotIndex, Capacity capacity) {
        return persistenceFailure();
    }

    private static VaultResult<Void> persistenceFailure() {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, PERSISTENCE_NOT_INITIALIZED);
    }
}
