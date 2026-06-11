package dev.invisiblespiders.havenvault.plugin.menu;

import dev.invisiblespiders.havenvault.api.model.StorageSlotView;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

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

    private static org.bukkit.inventory.ItemStack slotItem(
        StorageSlotView slot, GuiSettings.StorageGui gui
    ) {
        if (slot.itemFingerprint().isEmpty() || slot.quantity() == 0) {
            return gui.filler.build();
        }
        String cap = slot.capacity().isUnlimited()
            ? "unlimited"
            : String.valueOf(slot.capacity().limit().getAsLong());
        return gui.slotItem.build(Map.of(
            "slot_index", String.valueOf(slot.slotIndex()),
            "quantity",   String.valueOf(slot.quantity()),
            "capacity",   cap
        ));
    }
}
