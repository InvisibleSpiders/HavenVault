package dev.invisiblespiders.havenvault.plugin.menu;

import dev.invisiblespiders.havenvault.api.model.StorageSlotView;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.storage.ItemIdentity;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class StorageMenu {

    private static final int BOTTOM_ROW_START = GuiSettings.StorageGui.SLOTS_PER_PAGE;
    private static final int BOTTOM_ROW_SIZE  = GuiSettings.StorageGui.INVENTORY_SIZE - BOTTOM_ROW_START;
    private static final int MAX_LORE_ITEMS   = 10;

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
            holder, GuiSettings.StorageGui.INVENTORY_SIZE, gui.title(player, safePage + 1, total));
        holder.setInventory(inv);

        // Fill item rows
        int offset = safePage * GuiSettings.StorageGui.SLOTS_PER_PAGE;
        List<StorageSlotView> pageSlots = allSlots.subList(
            Math.min(offset, allSlots.size()),
            Math.min(offset + GuiSettings.StorageGui.SLOTS_PER_PAGE, allSlots.size())
        );
        for (int i = 0; i < pageSlots.size(); i++) {
            inv.setItem(i, slotItem(player, pageSlots.get(i), gui));
        }
        for (int i = pageSlots.size(); i < GuiSettings.StorageGui.SLOTS_PER_PAGE; i++) {
            inv.setItem(i, gui.filler.build(player));
        }

        // Fill bottom row with fillers, then overlay page icons
        for (int i = BOTTOM_ROW_START; i < GuiSettings.StorageGui.INVENTORY_SIZE; i++) {
            inv.setItem(i, gui.filler.build(player));
        }
        int displayCount = Math.min(total, BOTTOM_ROW_SIZE);
        int startPage, startSlot;
        if (total <= BOTTOM_ROW_SIZE) {
            startPage = 0;
            startSlot = BOTTOM_ROW_START + (BOTTOM_ROW_SIZE - total) / 2;
        } else {
            startPage = Math.max(0, Math.min(safePage - BOTTOM_ROW_SIZE / 2, total - BOTTOM_ROW_SIZE));
            startSlot = BOTTOM_ROW_START;
        }
        for (int i = 0; i < displayCount; i++) {
            int p = startPage + i;
            inv.setItem(startSlot + i, buildPageIcon(player, allSlots, p, safePage, total, gui));
        }

        player.openInventory(inv);
    }

    static ItemStack buildPageIcon(
        Player player, List<StorageSlotView> allSlots, int page, int currentPage, int totalPages,
        GuiSettings.StorageGui gui
    ) {
        boolean isCurrent = page == currentPage;
        GuiSettings.ButtonConfig config = isCurrent ? gui.currentPageIcon : gui.pageIcon;
        Material mat = isCurrent ? Material.ENDER_CHEST : Material.CHEST;
        ItemStack icon = config.buildWith(player, mat, Map.of(
            "page", String.valueOf(page + 1),
            "total_pages", String.valueOf(totalPages)
        ));

        int start = page * GuiSettings.StorageGui.SLOTS_PER_PAGE;
        int end = Math.min(start + GuiSettings.StorageGui.SLOTS_PER_PAGE, allSlots.size());
        List<String> itemLines = allSlots.subList(start, end).stream()
            .filter(s -> s.itemFingerprint().isPresent() && s.quantity() > 0)
            .map(s -> "§7" + s.itemBlob()
                .map(ItemIdentity::fromBlob)
                .map(StorageMenu::friendlyName)
                .orElse("Unknown"))
            .toList();

        if (!itemLines.isEmpty()) {
            ItemMeta meta = icon.getItemMeta();
            if (meta != null) {
                List<String> lore = new ArrayList<>(meta.getLore() != null ? meta.getLore() : List.of());
                if (!lore.isEmpty()) lore.add("§8─────");
                int shown = Math.min(itemLines.size(), MAX_LORE_ITEMS);
                lore.addAll(itemLines.subList(0, shown));
                if (itemLines.size() > MAX_LORE_ITEMS) {
                    lore.add("§8...and " + (itemLines.size() - MAX_LORE_ITEMS) + " more");
                }
                meta.setLore(lore);
                icon.setItemMeta(meta);
            }
        }
        return icon;
    }

    private static ItemStack slotItem(Player player, StorageSlotView slot, GuiSettings.StorageGui gui) {
        if (slot.itemFingerprint().isEmpty() || slot.quantity() == 0) {
            return gui.emptySlot.build(player, Map.of("slot_index", String.valueOf(slot.slotIndex())));
        }
        String cap = slot.capacity().isUnlimited()
            ? "unlimited"
            : String.valueOf(slot.capacity().limit().getAsLong());

        Optional<ItemStack> stored = slot.itemBlob().map(ItemIdentity::fromBlob);
        Material material = stored.map(ItemStack::getType).orElse(gui.slotItem.material());
        String itemName = stored.map(StorageMenu::friendlyName).orElse("Unknown");

        return gui.slotItem.buildWith(player, material, Map.of(
            "slot_index", String.valueOf(slot.slotIndex()),
            "quantity",   String.valueOf(slot.quantity()),
            "capacity",   cap,
            "item_name",  itemName
        ));
    }

    static String friendlyName(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName()) return meta.getDisplayName();
        String raw = item.getType().name().replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(raw.charAt(0)) + raw.substring(1);
    }
}
