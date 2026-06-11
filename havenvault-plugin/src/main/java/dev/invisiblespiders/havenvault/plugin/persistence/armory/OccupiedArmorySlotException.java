package dev.invisiblespiders.havenvault.plugin.persistence.armory;

public final class OccupiedArmorySlotException extends RuntimeException {
    public OccupiedArmorySlotException() {
        super("Cannot remove armory slots that still contain gear sets.");
    }
}
