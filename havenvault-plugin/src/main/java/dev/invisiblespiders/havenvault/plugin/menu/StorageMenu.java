package dev.invisiblespiders.havenvault.plugin.menu;

import dev.invisiblespiders.havenvault.api.model.StorageSlotView;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class StorageMenu {

    static final int SLOTS_PER_PAGE = 45;
    static final int INVENTORY_SIZE = 54;
    static final int NAV_PREV_SLOT = 45;
    static final int NAV_NEXT_SLOT = 53;

    private StorageMenu() {}

    public static void open(Player player, HavenVaultStorageService service, int page) {
        List<StorageSlotView> allSlots = service.slots(player.getUniqueId());
        int totalPages = Math.max(1, (int) Math.ceil((double) allSlots.size() / SLOTS_PER_PAGE));
        int safePage = Math.max(0, Math.min(page, totalPages - 1));

        StorageMenuHolder holder = new StorageMenuHolder(player.getUniqueId(), safePage);
        Inventory inventory = Bukkit.createInventory(holder, INVENTORY_SIZE,
            "Storage (Page " + (safePage + 1) + "/" + totalPages + ")");
        holder.setInventory(inventory);

        int offset = safePage * SLOTS_PER_PAGE;
        List<StorageSlotView> pageSlots = allSlots.subList(
            Math.min(offset, allSlots.size()),
            Math.min(offset + SLOTS_PER_PAGE, allSlots.size())
        );

        for (int i = 0; i < pageSlots.size(); i++) {
            inventory.setItem(i, buildSlotItem(pageSlots.get(i)));
        }
        for (int i = pageSlots.size(); i < SLOTS_PER_PAGE; i++) {
            inventory.setItem(i, buildEmptyFiller());
        }

        if (safePage > 0) inventory.setItem(NAV_PREV_SLOT, buildNavItem(Material.ARROW, "Previous Page"));
        if (safePage < totalPages - 1) inventory.setItem(NAV_NEXT_SLOT, buildNavItem(Material.ARROW, "Next Page"));

        player.openInventory(inventory);
    }

    static ItemStack buildSlotItem(StorageSlotView slot) {
        if (slot.itemFingerprint().isEmpty() || slot.quantity() == 0) {
            return buildAssignedEmptySlot(slot.slotIndex());
        }
        ItemStack display = new ItemStack(Material.PAPER);
        ItemMeta meta = display.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§7Slot " + slot.slotIndex() + " §8— §f" + slot.quantity() + " stored");
            String cap = slot.capacity().isUnlimited() ? "unlimited"
                : String.valueOf(slot.capacity().limit().getAsLong());
            meta.setLore(List.of("§7Capacity: §f" + cap, "§eShift-click §7to withdraw"));
            display.setItemMeta(meta);
        }
        return display;
    }

    private static ItemStack buildAssignedEmptySlot(int slotIndex) {
        ItemStack item = new ItemStack(Material.LIME_STAINED_GLASS_PANE);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§aSlot " + slotIndex + " §7— Empty");
            meta.setLore(List.of("§7Use §e/deposit §7to fill this slot"));
            item.setItemMeta(meta);
        }
        return item;
    }

    private static ItemStack buildEmptyFiller() {
        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = filler.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(" ");
            filler.setItemMeta(meta);
        }
        return filler;
    }

    private static ItemStack buildNavItem(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            item.setItemMeta(meta);
        }
        return item;
    }
}
