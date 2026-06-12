package dev.invisiblespiders.havenvault.plugin.storage;

import org.bukkit.inventory.ItemStack;

public final class DefaultStorageItemCodec implements StorageItemCodec {
    public static final DefaultStorageItemCodec INSTANCE = new DefaultStorageItemCodec();

    private DefaultStorageItemCodec() {}

    @Override
    public String fingerprint(ItemStack item) {
        return ItemIdentity.fingerprint(item);
    }

    @Override
    public byte[] toBlob(ItemStack item) {
        return ItemIdentity.toBlob(item);
    }

    @Override
    public ItemStack fromBlob(byte[] blob) {
        return ItemIdentity.fromBlob(blob);
    }
}
