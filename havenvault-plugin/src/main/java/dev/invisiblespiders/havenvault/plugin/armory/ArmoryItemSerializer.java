package dev.invisiblespiders.havenvault.plugin.armory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.bukkit.inventory.ItemStack;

public final class ArmoryItemSerializer {

    public static final int SLOT_COUNT = 6;

    private ArmoryItemSerializer() {}

    public static byte[] serialize(ItemStack[] equipment) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);
        dos.writeInt(SLOT_COUNT);
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack item = (i < equipment.length) ? equipment[i] : null;
            if (item == null || item.getType().isAir()) {
                dos.writeInt(0);
            } else {
                byte[] bytes = item.serializeAsBytes();
                dos.writeInt(bytes.length);
                dos.write(bytes);
            }
        }
        return baos.toByteArray();
    }

    public static ItemStack[] deserialize(byte[] data) throws IOException {
        DataInputStream dis = new DataInputStream(new ByteArrayInputStream(data));
        int count = dis.readInt();
        ItemStack[] equipment = new ItemStack[SLOT_COUNT];
        for (int i = 0; i < Math.min(count, SLOT_COUNT); i++) {
            int len = dis.readInt();
            if (len > 0) {
                byte[] bytes = new byte[len];
                dis.readFully(bytes);
                equipment[i] = ItemStack.deserializeBytes(bytes);
            }
        }
        return equipment;
    }
}
