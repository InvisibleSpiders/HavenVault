package dev.invisiblespiders.havenvault.plugin.claim;

public record PurchaseResult(boolean success, int newLimit, double cost, String message) {

    public static PurchaseResult success(int newLimit, double cost) {
        return new PurchaseResult(true, newLimit, cost, null);
    }

    public static PurchaseResult failure(String message) {
        return new PurchaseResult(false, 0, 0.0, message);
    }
}
