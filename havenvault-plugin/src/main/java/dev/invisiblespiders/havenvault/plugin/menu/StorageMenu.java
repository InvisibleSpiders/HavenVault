package dev.invisiblespiders.havenvault.plugin.menu;

import dev.invisiblespiders.havenvault.api.model.StorageSlotView;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.storage.ItemIdentity;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class StorageMenu {

    private StorageMenu() {}

    public static void open(
        Player player, HavenVaultStorageService service, int page, GuiSettings.StorageGui gui
    ) {
        List<StorageSlotView> allSlots = service.slots(player.getUniqueId());
        int total = Math.max(1,
            (int) Math.ceil((double) allSlots.size() / GuiSettings.StorageGui.SLOTS_PER_PAGE));
        int safePage = Math.max(0, Math.min(page, total - 1));

        StorageMenuHolder holder = new StorageMenuHolder(player.getUniqueId(), safePage);
        Inventory inv = Bukkit.createInventory(
            holder, GuiSettings.StorageGui.INVENTORY_SIZE, gui.title(safePage + 1, total));
        holder.setInventory(inv);

        int offset = safePage * GuiSettings.StorageGui.SLOTS_PER_PAGE;
        List<StorageSlotView> pageSlots = allSlots.subList(
            Math.min(offset, allSlots.size()),
            Math.min(offset + GuiSettings.StorageGui.SLOTS_PER_PAGE, allSlots.size())
        );

        for (int i = 0; i < pageSlots.size(); i++) {
            inv.setItem(i, slotItem(pageSlots.get(i), gui));
        }
        for (int i = pageSlots.size(); i < GuiSettings.StorageGui.SLOTS_PER_PAGE; i++) {
            inv.setItem(i, gui.filler.build());
        }

        if (safePage > 0) inv.setItem(gui.navPrevSlot, gui.navPrev.build());
        if (safePage < total - 1) inv.setItem(gui.navNextSlot, gui.navNext.build());

        player.openInventory(inv);
    }

    private static ItemStack slotItem(StorageSlotView slot, GuiSettings.StorageGui gui) {
        if (slot.itemFingerprint().isEmpty() || slot.quantity() == 0) {
            return gui.emptySlot.build();
        }
        String cap = slot.capacity().isUnlimited()
            ? "unlimited"
            : String.valueOf(slot.capacity().limit().getAsLong());

        Optional<ItemStack> stored = slot.itemBlob().map(ItemIdentity::fromBlob);
        Material material = stored.map(ItemStack::getType).orElse(gui.slotItem.material());
        String itemName = stored.map(StorageMenu::friendlyName).orElse("Unknown");

        return gui.slotItem.buildWith(material, Map.of(
            "slot_index", String.valueOf(slot.slotIndex()),
            "quantity",   String.valueOf(slot.quantity()),
            "capacity",   cap,
            "item_name",  itemName
        ));
    }

    private static String friendlyName(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName()) return meta.getDisplayName();
        String raw = item.getType().name().replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(raw.charAt(0)) + raw.substring(1);
    }
}
