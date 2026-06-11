package dev.invisiblespiders.havenvault.plugin.persistence.armory;

public final class ArmorySlotNotFoundException extends RuntimeException {
    public ArmorySlotNotFoundException(int slotIndex) {
        super("Armory slot not found: " + slotIndex);
    }
}
