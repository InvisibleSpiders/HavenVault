package dev.invisiblespiders.havenvault.plugin.service;

import dev.invisiblespiders.havenvault.api.model.ArmorySetView;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.plugin.persistence.armory.ArmorySlotNotFoundException;
import dev.invisiblespiders.havenvault.plugin.persistence.armory.ArmorySlotRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.armory.ArmorySlotRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.armory.OccupiedArmorySlotException;
import dev.invisiblespiders.havenvault.plugin.armory.ArmoryItemSerializer;
import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.inventory.ItemStack;

public final class ArmoryServiceImpl implements HavenVaultArmoryService {

    private static final String PERSISTENCE_NOT_INITIALIZED =
        "Armory persistence is not initialized.";

    private final ArmorySlotRepository repository;

    /** Full constructor — used in production. */
    public ArmoryServiceImpl(ArmorySlotRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    /** No-op stub constructor — used when persistence is not available. */
    public ArmoryServiceImpl() {
        this.repository = null;
    }

    @Override
    public List<ArmorySetView> sets(UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        if (repository == null) return List.of();
        try {
            return repository.findSlots(playerId).stream()
                .map(ArmoryServiceImpl::toView)
                .toList();
        } catch (SQLException e) {
            return List.of();
        }
    }

    @Override
    public VaultResult<Void> setSlotCount(UUID playerId, int slots) {
        Objects.requireNonNull(playerId, "playerId");
        if (repository == null) return persistenceFailure();
        try {
            repository.setSlotCount(playerId, slots);
            return VaultResult.success(null);
        } catch (OccupiedArmorySlotException e) {
            return VaultResult.failure(VaultFailure.SLOT_OCCUPIED, e.getMessage());
        } catch (SQLException | RuntimeException e) {
            return armoryError(e);
        }
    }

    @Override
    public VaultResult<Void> addSlots(UUID playerId, int amount) {
        Objects.requireNonNull(playerId, "playerId");
        if (repository == null) return persistenceFailure();
        try {
            repository.addSlots(playerId, amount);
            return VaultResult.success(null);
        } catch (SQLException | RuntimeException e) {
            return armoryError(e);
        }
    }

    @Override
    public VaultResult<Void> removeSlots(UUID playerId, int amount, boolean force) {
        Objects.requireNonNull(playerId, "playerId");
        if (repository == null) return persistenceFailure();
        try {
            repository.removeSlots(playerId, amount, force);
            return VaultResult.success(null);
        } catch (OccupiedArmorySlotException e) {
            return VaultResult.failure(VaultFailure.SLOT_OCCUPIED, e.getMessage());
        } catch (SQLException | RuntimeException e) {
            return armoryError(e);
        }
    }

    @Override
    public VaultResult<ArmorySetView> rename(UUID playerId, int slotIndex, String name) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(name, "name");
        if (repository == null) return persistenceFailureView();
        try {
            ArmorySlotRecord updated = repository.renameSlot(playerId, slotIndex, name);
            return VaultResult.success(toView(updated));
        } catch (ArmorySlotNotFoundException e) {
            return VaultResult.failure(VaultFailure.NO_SLOT, e.getMessage());
        } catch (SQLException | RuntimeException e) {
            return armoryError(e);
        }
    }

    @Override
    public VaultResult<ArmorySetView> saveSet(UUID playerId, int slotIndex, String name, ItemStack[] equipment) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(equipment, "equipment");
        if (repository == null) return persistenceFailureView();
        try {
            byte[] blob = ArmoryItemSerializer.serialize(equipment);
            ArmorySlotRecord updated = repository.saveItems(playerId, slotIndex, blob);
            if (!name.isEmpty()) {
                updated = repository.renameSlot(playerId, slotIndex, name);
            }
            return VaultResult.success(toView(updated));
        } catch (ArmorySlotNotFoundException e) {
            return VaultResult.failure(VaultFailure.NO_SLOT, e.getMessage());
        } catch (IOException | SQLException | RuntimeException e) {
            return armoryError(e);
        }
    }

    @Override
    public VaultResult<ItemStack[]> loadEquipment(UUID playerId, int slotIndex) {
        Objects.requireNonNull(playerId, "playerId");
        if (repository == null) return armoryError(new IllegalStateException(PERSISTENCE_NOT_INITIALIZED));
        try {
            Optional<ArmorySlotRecord> slot = repository.findSlot(playerId, slotIndex);
            if (slot.isEmpty()) {
                return VaultResult.failure(VaultFailure.NO_SLOT, "Armory slot not found: " + slotIndex);
            }
            if (!slot.get().occupied()) {
                return VaultResult.failure(VaultFailure.NO_SLOT, "Armory slot " + slotIndex + " is empty.");
            }
            byte[] blob = slot.get().itemsBlob().orElseThrow();
            return VaultResult.success(ArmoryItemSerializer.deserialize(blob));
        } catch (IOException | SQLException | RuntimeException e) {
            return armoryError(e);
        }
    }

    @Override
    public VaultResult<ArmorySetView> clearSet(UUID playerId, int slotIndex) {
        Objects.requireNonNull(playerId, "playerId");
        if (repository == null) return persistenceFailureView();
        try {
            ArmorySlotRecord updated = repository.clearItems(playerId, slotIndex);
            return VaultResult.success(toView(updated));
        } catch (ArmorySlotNotFoundException e) {
            return VaultResult.failure(VaultFailure.NO_SLOT, e.getMessage());
        } catch (SQLException | RuntimeException e) {
            return armoryError(e);
        }
    }

    private static ArmorySetView toView(ArmorySlotRecord record) {
        return new ArmorySetView(
            record.playerId(),
            record.slotIndex(),
            record.name(),
            record.occupied()
        );
    }

    private static VaultResult<Void> persistenceFailure() {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, PERSISTENCE_NOT_INITIALIZED);
    }

    private static VaultResult<ArmorySetView> persistenceFailureView() {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, PERSISTENCE_NOT_INITIALIZED);
    }

    private static <T> VaultResult<T> armoryError(Exception e) {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, e.getMessage());
    }
}
