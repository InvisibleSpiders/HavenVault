package dev.invisiblespiders.havenvault.plugin.menu;

import dev.invisiblespiders.havenvault.api.model.StorageSlotView;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.storage.ItemIdentity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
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

        for (int i = BOTTOM_ROW_START; i < GuiSettings.StorageGui.INVENTORY_SIZE; i++) {
            inv.setItem(i, gui.filler.build(player));
        }
        int displayCount = Math.min(total, BOTTOM_ROW_SIZE);
        int startPage;
        int startSlot;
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
        ItemStack icon = config.buildWith(player, pageIconMaterial(isCurrent, gui), Map.of(
            "page", String.valueOf(page + 1),
            "total_pages", String.valueOf(totalPages)
        ));

        int start = page * GuiSettings.StorageGui.SLOTS_PER_PAGE;
        int end = Math.min(start + GuiSettings.StorageGui.SLOTS_PER_PAGE, allSlots.size());
        PageListRender pageList = renderPageList(
            player,
            pageListEntries(allSlots.subList(start, end)),
            gui.pageList
        );

        if (!pageList.lines().isEmpty()) {
            ItemMeta meta = icon.getItemMeta();
            if (meta != null) {
                List<String> lore = new ArrayList<>(meta.getLore() != null ? meta.getLore() : List.of());
                if (!lore.isEmpty() && !gui.pageList.separator().isBlank()) {
                    lore.add(gui.pageList.separator(player));
                }
                lore.addAll(pageList.lines());
                if (pageList.remaining() > 0 && !gui.pageList.overflowFormat().isBlank()) {
                    lore.add(gui.pageList.overflow(player, pageList.remaining()));
                }
                meta.setLore(lore);
                icon.setItemMeta(meta);
            }
        }
        return icon;
    }

    static Material pageIconMaterial(boolean isCurrent, GuiSettings.StorageGui gui) {
        return isCurrent ? gui.currentPageIcon.material() : gui.pageIcon.material();
    }

    static PageListRender renderPageList(
        Player player, List<PageListEntry> entries, GuiSettings.PageListConfig config
    ) {
        List<PageListEntry> ordered = switch (config.mode()) {
            case FIRST_SLOTS -> entries.stream()
                .sorted(Comparator.comparingInt(PageListEntry::slotIndex))
                .toList();
            case FULLEST_SLOTS -> entries.stream()
                .sorted(Comparator.comparingLong(PageListEntry::quantity).reversed()
                    .thenComparingInt(PageListEntry::slotIndex))
                .toList();
            case MOST_STORED_ITEMS -> aggregateByItem(entries).stream()
                .sorted(Comparator.comparingLong(PageListEntry::quantity).reversed()
                    .thenComparingInt(PageListEntry::slotIndex))
                .toList();
        };

        int shown = Math.min(config.limit(), ordered.size());
        List<String> lines = ordered.subList(0, shown).stream()
            .map(entry -> config.line(player, Map.of(
                "slot_index", String.valueOf(entry.slotIndex()),
                "item_name", entry.itemName(),
                "quantity", String.valueOf(entry.quantity())
            )))
            .toList();
        return new PageListRender(lines, ordered.size() - shown);
    }

    private static List<PageListEntry> pageListEntries(List<StorageSlotView> slots) {
        return slots.stream()
            .filter(slot -> slot.itemFingerprint().isPresent() && slot.quantity() > 0)
            .map(slot -> new PageListEntry(
                slot.slotIndex(),
                slot.itemFingerprint().orElse(""),
                slot.itemBlob()
                    .map(ItemIdentity::fromBlob)
                    .map(StorageMenu::friendlyName)
                    .orElse("Unknown"),
                slot.quantity()
            ))
            .toList();
    }

    private static List<PageListEntry> aggregateByItem(List<PageListEntry> entries) {
        Map<String, PageListEntry> aggregate = new LinkedHashMap<>();
        for (PageListEntry entry : entries) {
            aggregate.merge(
                entry.fingerprint(),
                entry,
                (left, right) -> new PageListEntry(
                    left.slotIndex(),
                    left.fingerprint(),
                    left.itemName(),
                    left.quantity() + right.quantity()
                )
            );
        }
        return List.copyOf(aggregate.values());
    }

    record PageListEntry(int slotIndex, String fingerprint, String itemName, long quantity) {}

    record PageListRender(List<String> lines, int remaining) {}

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
        return friendlyMaterialName(item.getType());
    }

    static String friendlyMaterialName(Material material) {
        String[] words = material.name().toLowerCase(Locale.ROOT).split("_");
        List<String> formatted = new ArrayList<>(words.length);
        for (String word : words) {
            if (word.isBlank()) continue;
            formatted.add(Character.toUpperCase(word.charAt(0)) + word.substring(1));
        }
        return String.join(" ", formatted);
    }
}
