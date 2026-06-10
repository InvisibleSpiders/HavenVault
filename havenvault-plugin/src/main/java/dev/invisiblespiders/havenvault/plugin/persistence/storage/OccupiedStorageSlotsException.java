package dev.invisiblespiders.havenvault.plugin.persistence.storage;

public final class OccupiedStorageSlotsException extends StorageRepositoryException {
    public OccupiedStorageSlotsException() {
        super("Cannot remove storage slots that still contain items.");
    }
}
