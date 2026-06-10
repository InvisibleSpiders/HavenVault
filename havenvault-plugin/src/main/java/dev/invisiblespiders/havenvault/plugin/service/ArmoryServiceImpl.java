package dev.invisiblespiders.havenvault.plugin.service;

import dev.invisiblespiders.havenvault.api.model.ArmorySetView;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import java.util.List;
import java.util.UUID;

public final class ArmoryServiceImpl implements HavenVaultArmoryService {
    private static final String PERSISTENCE_NOT_INITIALIZED =
        "Armory persistence is not initialized.";

    @Override
    public List<ArmorySetView> sets(UUID playerId) {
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
    public VaultResult<ArmorySetView> rename(UUID playerId, int slotIndex, String name) {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, PERSISTENCE_NOT_INITIALIZED);
    }

    private static VaultResult<Void> persistenceFailure() {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, PERSISTENCE_NOT_INITIALIZED);
    }
}
