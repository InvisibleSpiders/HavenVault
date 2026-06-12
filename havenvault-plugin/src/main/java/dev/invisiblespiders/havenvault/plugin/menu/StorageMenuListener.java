package dev.invisiblespiders.havenvault.plugin.menu;

import dev.invisiblespiders.havenvault.api.model.StorageSlotView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.storage.ItemBlacklist;
import dev.invisiblespiders.havenvault.plugin.storage.ItemIdentity;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

public final class StorageMenuListener implements Listener {

    private final HavenVaultStorageService storageService;
    private final Supplier<GuiSettings.StorageGui> gui;
    private final Supplier<ItemBlacklist> blacklist;
    private final Messages messages;

    public StorageMenuListener(
        HavenVaultStorageService storageService,
        Supplier<GuiSettings.StorageGui> gui,
        Supplier<ItemBlacklist> blacklist,
        Messages messages
    ) {
        this.storageService = storageService;
        this.gui = gui;
        this.blacklist = blacklist;
        this.messages = messages;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory topInventory = event.getView().getTopInventory();
        InventoryHolder holder = topInventory.getHolder();
        if (!(holder instanceof StorageMenuHolder menuHolder)) return;

        event.setCancelled(true);

        int rawSlot = event.getRawSlot();
        boolean inTopInventory = rawSlot < topInventory.getSize();

        if (inTopInventory) {
            handleTopClick(event, player, menuHolder, rawSlot);
        } else {
            handleBottomClick(event, player, menuHolder, topInventory);
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        Inventory topInventory = event.getView().getTopInventory();
        if (topInventory.getHolder() instanceof StorageMenuHolder) {
            event.setCancelled(true);
        }
    }

    private void handleTopClick(
        InventoryClickEvent event,
        Player player,
        StorageMenuHolder menuHolder,
        int slot
    ) {
        if (slot < 0 || slot >= GuiSettings.StorageGui.SLOTS_PER_PAGE) {
            handleBottomRowClick(player, menuHolder, slot);
            return;
        }

        ClickType click = event.getClick();
        if (click != ClickType.SHIFT_LEFT && click != ClickType.SHIFT_RIGHT && click != ClickType.LEFT) {
            return;
        }

        List<StorageSlotView> slots = storageService.slots(player.getUniqueId());
        int page = menuHolder.page();
        int slotIndex = page * GuiSettings.StorageGui.SLOTS_PER_PAGE + slot;
        if (slotIndex >= slots.size()) return;

        StorageSlotView slotView = slots.get(slotIndex);
        if (slotView.itemFingerprint().isEmpty() || slotView.quantity() == 0) {
            ItemStack cursor = player.getItemOnCursor();
            if (cursor != null && !cursor.getType().isAir()) {
                tryCursorDeposit(player, menuHolder, slotIndex, cursor);
            }
            return;
        }

        Optional<ItemStack> storedItem = slotView.itemBlob().map(ItemIdentity::fromBlob);
        if (storedItem.isEmpty()) {
            messages.send(player, "storage.withdraw-failed", "&cWithdraw failed: {reason}",
                Map.of("reason", "Stored item is unavailable."));
            return;
        }

        ItemStack prototype = storedItem.get();
        int maxStackSize = Math.max(1, prototype.getMaxStackSize());
        boolean isShift = event.isShiftClick();
        long toWithdraw = isShift ? slotView.quantity() : Math.min(maxStackSize, slotView.quantity());
        long freeSpace = countFreeInventorySpace(
            player.getInventory().getStorageContents(),
            prototype,
            toWithdraw
        );
        long actualWithdraw = Math.min(toWithdraw, freeSpace);
        if (actualWithdraw <= 0) {
            messages.send(player, "storage.inventory-full", "&cInventory full.");
            return;
        }

        long remaining = actualWithdraw;
        boolean movedAny = false;
        while (remaining > 0) {
            long batch = Math.min(remaining, maxStackSize);
            VaultResult<ItemStack> result = storageService.withdraw(player.getUniqueId(), slotIndex, batch);
            if (!result.succeeded()) {
                if (!movedAny) {
                    messages.send(player, "storage.withdraw-failed", "&cWithdraw failed: {reason}",
                        Map.of("reason", result.message()));
                }
                break;
            }

            Optional<ItemStack> item = result.value();
            if (item.isEmpty() || item.get().getAmount() <= 0) break;

            int withdrawn = item.get().getAmount();
            Map<Integer, ItemStack> leftovers = player.getInventory().addItem(item.get());
            long overflow = leftovers.values().stream().mapToLong(ItemStack::getAmount).sum();
            if (!leftovers.isEmpty()) {
                leftovers.values().forEach(leftover -> storageService.deposit(
                    player.getUniqueId(), slotIndex, leftover
                ));
            }
            long accepted = Math.max(0, withdrawn - overflow);
            if (accepted == 0) break;
            movedAny = true;
            remaining -= accepted;
        }

        if (movedAny) {
            refreshMenu(player, menuHolder);
        }
    }

    private void handleBottomClick(
        InventoryClickEvent event,
        Player player,
        StorageMenuHolder menuHolder,
        Inventory topInventory
    ) {
        ClickType click = event.getClick();
        if (click != ClickType.SHIFT_LEFT && click != ClickType.SHIFT_RIGHT && click != ClickType.LEFT) {
            return;
        }
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType().isAir()) return;
        if (blacklist.get().isBlacklisted(clicked.getType())) {
            messages.send(player, "storage.blacklisted", "&cThat item cannot be stored.");
            return;
        }

        List<StorageSlotView> slots = storageService.slots(player.getUniqueId());
        String fingerprint = ItemIdentity.fingerprint(clicked);

        for (StorageSlotView slot : slots) {
            if (slot.itemFingerprint().map(fp -> fp.equals(fingerprint)).orElse(false)) {
                tryDeposit(player, menuHolder, slot.slotIndex(), clicked);
                return;
            }
        }
        for (StorageSlotView slot : slots) {
            if (slot.itemFingerprint().isEmpty()) {
                tryDeposit(player, menuHolder, slot.slotIndex(), clicked);
                return;
            }
        }
        messages.send(player, "storage.no-available-slots", "&eNo available storage slots.");
    }

    private void tryCursorDeposit(Player player, StorageMenuHolder menuHolder, int slotIndex, ItemStack cursor) {
        if (blacklist.get().isBlacklisted(cursor.getType())) {
            messages.send(player, "storage.blacklisted", "&cThat item cannot be stored.");
            return;
        }
        VaultResult<Long> result = storageService.deposit(player.getUniqueId(), slotIndex, cursor);
        if (result.succeeded()) {
            long deposited = result.value().orElse(0L);
            if (deposited > 0) {
                int remaining = cursor.getAmount() - (int) Math.min(deposited, cursor.getAmount());
                if (remaining <= 0) {
                    player.setItemOnCursor(null);
                } else {
                    ItemStack updated = cursor.clone();
                    updated.setAmount(remaining);
                    player.setItemOnCursor(updated);
                }
                refreshMenu(player, menuHolder);
            }
        } else {
            messages.send(player, "storage.deposit-failed", "&cDeposit failed: {reason}",
                Map.of("reason", result.message()));
        }
    }

    private void tryDeposit(Player player, StorageMenuHolder menuHolder, int slotIndex, ItemStack item) {
        if (blacklist.get().isBlacklisted(item.getType())) {
            messages.send(player, "storage.blacklisted", "&cThat item cannot be stored.");
            return;
        }
        VaultResult<Long> result = storageService.deposit(player.getUniqueId(), slotIndex, item);
        if (result.succeeded()) {
            long deposited = result.value().orElse(0L);
            if (deposited > 0) {
                ItemStack inInventory = item.clone();
                inInventory.setAmount((int) Math.min(deposited, inInventory.getAmount()));
                player.getInventory().removeItem(inInventory);
                refreshMenu(player, menuHolder);
            }
        } else {
            messages.send(player, "storage.deposit-failed", "&cDeposit failed: {reason}",
                Map.of("reason", result.message()));
        }
    }

    private void handleBottomRowClick(Player player, StorageMenuHolder menuHolder, int slot) {
        int bottomRowStart = GuiSettings.StorageGui.SLOTS_PER_PAGE;
        int bottomRowEnd   = GuiSettings.StorageGui.INVENTORY_SIZE - 1;
        if (slot < bottomRowStart || slot > bottomRowEnd) return;

        List<StorageSlotView> allSlots = storageService.slots(player.getUniqueId());
        int total = Math.max(1,
            (int) Math.ceil((double) allSlots.size() / GuiSettings.StorageGui.SLOTS_PER_PAGE));
        int bottomRowSize = GuiSettings.StorageGui.INVENTORY_SIZE - bottomRowStart;

        int startPage, startSlot;
        if (total <= bottomRowSize) {
            startPage = 0;
            startSlot = bottomRowStart + (bottomRowSize - total) / 2;
        } else {
            startPage = Math.max(0, Math.min(menuHolder.page() - bottomRowSize / 2, total - bottomRowSize));
            startSlot = bottomRowStart;
        }

        int relative = slot - startSlot;
        if (relative < 0 || relative >= Math.min(total, bottomRowSize)) return;
        StorageMenu.open(player, storageService, startPage + relative, gui.get());
    }

    private void refreshMenu(Player player, StorageMenuHolder menuHolder) {
        StorageMenu.open(player, storageService, menuHolder.page(), gui.get());
    }

    static long countFreeInventorySpace(ItemStack[] contents, ItemStack prototype, long requestedAmount) {
        if (requestedAmount <= 0) return 0;
        int maxStackSize = Math.max(1, prototype.getMaxStackSize());
        long free = 0;
        for (ItemStack item : contents) {
            if (item == null || item.getAmount() <= 0) {
                free += maxStackSize;
            } else if (item.isSimilar(prototype)) {
                free += Math.max(0, maxStackSize - item.getAmount());
            }
            if (free >= requestedAmount) {
                return requestedAmount;
            }
        }
        return Math.min(free, requestedAmount);
    }
}
