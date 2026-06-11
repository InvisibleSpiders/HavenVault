package dev.invisiblespiders.havenvault.plugin.storage;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.bukkit.inventory.ItemStack;

public final class ItemIdentity {

    private ItemIdentity() {}

    /**
     * Returns a stable 64-char hex SHA-256 fingerprint of the item, ignoring stack size.
     * Two item stacks with the same material, meta, enchantments, etc. but different amounts
     * will produce the same fingerprint.
     */
    public static String fingerprint(ItemStack item) {
        ItemStack normalized = item.clone();
        normalized.setAmount(1);
        byte[] bytes = normalized.serializeAsBytes();
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public static byte[] toBlob(ItemStack item) {
        return item.serializeAsBytes();
    }

    public static ItemStack fromBlob(byte[] blob) {
        return ItemStack.deserializeBytes(blob);
    }

    public static boolean matches(ItemStack item, String fingerprint) {
        return fingerprint(item).equals(fingerprint);
    }
}
