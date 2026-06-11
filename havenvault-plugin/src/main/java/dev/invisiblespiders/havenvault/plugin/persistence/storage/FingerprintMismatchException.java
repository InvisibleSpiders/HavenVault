package dev.invisiblespiders.havenvault.plugin.persistence.storage;

public final class FingerprintMismatchException extends StorageRepositoryException {
    public FingerprintMismatchException(int slotIndex) {
        super("Item does not match the item type stored in slot " + slotIndex + ".");
    }
}
