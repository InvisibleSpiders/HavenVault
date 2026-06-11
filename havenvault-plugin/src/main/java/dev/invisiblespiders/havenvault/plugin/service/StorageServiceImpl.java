package dev.invisiblespiders.havenvault.plugin.service;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import dev.invisiblespiders.havenvault.api.model.StorageSlotView;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.persistence.storage.FingerprintMismatchException;
import dev.invisiblespiders.havenvault.plugin.persistence.storage.OccupiedStorageSlotsException;
import dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotNotFoundException;
import dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageWithdrawalResult;
import dev.invisiblespiders.havenvault.plugin.storage.ItemIdentity;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.inventory.ItemStack;

public final class StorageServiceImpl implements HavenVaultStorageService {
    private static final String PERSISTENCE_NOT_INITIALIZED =
        "Storage persistence is not initialized.";
    private final StorageSlotRepository repository;

    public StorageServiceImpl() {
        this.repository = null;
    }

    public StorageServiceImpl(StorageSlotRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    @Override
    public List<StorageSlotView> slots(UUID playerId) {
        if (repository == null) {
            return List.of();
        }
        try {
            return repository.findSlots(playerId).stream()
                .map(StorageServiceImpl::toView)
                .toList();
        } catch (SQLException exception) {
            return List.of();
        }
    }

    @Override
    public VaultResult<Void> setSlotCount(UUID playerId, int slots) {
        if (repository == null) return persistenceFailure();
        try {
            repository.setSlotCount(playerId, slots);
            return VaultResult.success();
        } catch (OccupiedStorageSlotsException exception) {
            return VaultResult.failure(VaultFailure.SLOT_OCCUPIED, exception.getMessage());
        } catch (IllegalArgumentException | SQLException exception) {
            return storageError(exception);
        }
    }

    @Override
    public VaultResult<Void> addSlots(UUID playerId, int amount) {
        if (repository == null) return persistenceFailure();
        try {
            repository.addSlots(playerId, amount);
            return VaultResult.success();
        } catch (IllegalArgumentException | SQLException exception) {
            return storageError(exception);
        }
    }

    @Override
    public VaultResult<Void> removeSlots(UUID playerId, int amount, boolean force) {
        if (repository == null) return persistenceFailure();
        try {
            repository.removeSlots(playerId, amount, force);
            return VaultResult.success();
        } catch (OccupiedStorageSlotsException exception) {
            return VaultResult.failure(VaultFailure.SLOT_OCCUPIED, exception.getMessage());
        } catch (IllegalArgumentException | SQLException exception) {
            return storageError(exception);
        }
    }

    @Override
    public VaultResult<Void> setSlotCapacity(UUID playerId, int slotIndex, Capacity capacity) {
        if (repository == null) return persistenceFailure();
        try {
            repository.setSlotCapacity(playerId, slotIndex, capacity);
            return VaultResult.success();
        } catch (StorageSlotNotFoundException exception) {
            return VaultResult.failure(VaultFailure.NO_SLOT, exception.getMessage());
        } catch (IllegalArgumentException | SQLException exception) {
            return storageError(exception);
        }
    }

    @Override
    public VaultResult<Long> deposit(UUID playerId, int slotIndex, ItemStack item) {
        if (repository == null) return VaultResult.failure(VaultFailure.STORAGE_ERROR, PERSISTENCE_NOT_INITIALIZED);
        if (item == null || item.getType().isAir()) {
            return VaultResult.failure(VaultFailure.INVALID_ITEM, "Item is null or air.");
        }
        String fingerprint = ItemIdentity.fingerprint(item);
        byte[] blob = ItemIdentity.toBlob(item);
        try {
            long deposited = repository.depositToSlot(playerId, slotIndex, fingerprint, blob, item.getAmount());
            if (deposited == 0) return VaultResult.failure(VaultFailure.SLOT_FULL, "Storage slot is full.");
            return VaultResult.success(deposited);
        } catch (StorageSlotNotFoundException e) {
            return VaultResult.failure(VaultFailure.NO_SLOT, e.getMessage());
        } catch (FingerprintMismatchException e) {
            return VaultResult.failure(VaultFailure.INVALID_ITEM, e.getMessage());
        } catch (IllegalArgumentException | SQLException exception) {
            return storageError(exception);
        }
    }

    @Override
    public VaultResult<ItemStack> withdraw(UUID playerId, int slotIndex, long requestedAmount) {
        if (repository == null) return VaultResult.failure(VaultFailure.STORAGE_ERROR, PERSISTENCE_NOT_INITIALIZED);
        if (requestedAmount <= 0) {
            return VaultResult.failure(VaultFailure.STORAGE_ERROR, "requestedAmount must be positive.");
        }
        try {
            StorageWithdrawalResult withdrawal = repository.withdrawFromSlot(playerId, slotIndex, requestedAmount);
            if (withdrawal.actual() == 0 || withdrawal.blob() == null) {
                return VaultResult.failure(VaultFailure.SLOT_FULL, "No items to withdraw.");
            }
            ItemStack item = ItemIdentity.fromBlob(withdrawal.blob());
            item.setAmount((int) Math.min(withdrawal.actual(), item.getMaxStackSize()));
            return VaultResult.success(item);
        } catch (StorageSlotNotFoundException e) {
            return VaultResult.failure(VaultFailure.NO_SLOT, e.getMessage());
        } catch (IllegalArgumentException | SQLException exception) {
            return storageError(exception);
        }
    }

    private static StorageSlotView toView(StorageSlotRecord record) {
        return new StorageSlotView(
            record.playerId(),
            record.slotIndex(),
            record.itemFingerprint(),
            record.quantity(),
            record.capacity(),
            record.itemBlob()
        );
    }

    private static VaultResult<Void> persistenceFailure() {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, PERSISTENCE_NOT_INITIALIZED);
    }

    private static <T> VaultResult<T> storageError(Exception exception) {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, exception.getMessage());
    }
}
