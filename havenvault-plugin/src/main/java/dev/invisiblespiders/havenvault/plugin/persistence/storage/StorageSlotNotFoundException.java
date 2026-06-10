package dev.invisiblespiders.havenvault.plugin.persistence.storage;

public final class StorageSlotNotFoundException extends StorageRepositoryException {
    public StorageSlotNotFoundException(int slotIndex) {
        super("Storage slot " + slotIndex + " does not exist.");
    }
}
