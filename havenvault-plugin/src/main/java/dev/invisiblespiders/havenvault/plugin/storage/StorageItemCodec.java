package dev.invisiblespiders.havenvault.plugin.storage;

import org.bukkit.inventory.ItemStack;

public interface StorageItemCodec {
    String fingerprint(ItemStack item);

    byte[] toBlob(ItemStack item);

    ItemStack fromBlob(byte[] blob);
}
