package dev.invisiblespiders.havenvault.plugin.menu;

import dev.invisiblespiders.havenvault.api.model.StorageSlotView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.storage.ItemIdentity;
import java.util.List;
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

    public StorageMenuListener(HavenVaultStorageService storageService, Supplier<GuiSettings.StorageGui> gui) {
        this.storageService = storageService;
        this.gui = gui;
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
            handleBottomShiftClick(event, player, menuHolder, topInventory);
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
            handleNavClick(player, menuHolder, slot);
            return;
        }

        if (event.getClick() != ClickType.SHIFT_LEFT && event.getClick() != ClickType.SHIFT_RIGHT
                && event.getClick() != ClickType.LEFT) {
            return;
        }

        List<StorageSlotView> slots = storageService.slots(player.getUniqueId());
        int page = menuHolder.page();
        int slotIndex = page * GuiSettings.StorageGui.SLOTS_PER_PAGE + slot;
        if (slotIndex >= slots.size()) return;

        StorageSlotView slotView = slots.get(slotIndex);
        if (slotView.itemFingerprint().isEmpty() || slotView.quantity() == 0) {
            // Deposit cursor item onto empty slot
            ItemStack cursor = player.getItemOnCursor();
            if (cursor != null && !cursor.getType().isAir()) {
                tryCursorDeposit(player, menuHolder, slotIndex, cursor);
            }
            return;
        }

        int maxStack = 64;
        long toWithdraw = Math.min(maxStack, slotView.quantity());
        int freeSpace = countFreeInventorySpace(player, (int) toWithdraw);
        long actualWithdraw = Math.min(toWithdraw, freeSpace);
        if (actualWithdraw <= 0) {
            player.sendMessage("Your inventory is full.");
            return;
        }

        VaultResult<ItemStack> result = storageService.withdraw(player.getUniqueId(), slotIndex, actualWithdraw);
        if (result.succeeded()) {
            result.value().ifPresent(item -> player.getInventory().addItem(item));
            refreshMenu(player, menuHolder);
        } else {
            player.sendMessage("Withdraw failed: " + result.message());
        }
    }

    private void handleBottomShiftClick(
        InventoryClickEvent event,
        Player player,
        StorageMenuHolder menuHolder,
        Inventory topInventory
    ) {
        if (event.getClick() != ClickType.SHIFT_LEFT && event.getClick() != ClickType.SHIFT_RIGHT) {
            return;
        }
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType().isAir()) return;

        List<StorageSlotView> slots = storageService.slots(player.getUniqueId());
        String fingerprint = ItemIdentity.fingerprint(clicked);

        for (StorageSlotView slot : slots) {
            if (slot.itemFingerprint().map(fp -> fp.equals(fingerprint)).orElse(false)) {
                tryDeposit(player, menuHolder, slot.slotIndex(), clicked);
                return;
            }
        }
        // No fingerprint match — claim first empty slot (mirrors /deposit all for single item)
        for (StorageSlotView slot : slots) {
            if (slot.itemFingerprint().isEmpty()) {
                tryDeposit(player, menuHolder, slot.slotIndex(), clicked);
                return;
            }
        }
        player.sendMessage("§eNo available storage slots.");
    }

    private void tryCursorDeposit(Player player, StorageMenuHolder menuHolder, int slotIndex, ItemStack cursor) {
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
            player.sendMessage("Deposit failed: " + result.message());
        }
    }

    private void tryDeposit(Player player, StorageMenuHolder menuHolder, int slotIndex, ItemStack item) {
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
            player.sendMessage("Deposit failed: " + result.message());
        }
    }

    private void handleNavClick(Player player, StorageMenuHolder menuHolder, int slot) {
        GuiSettings.StorageGui g = gui.get();
        if (slot == g.navPrevSlot) {
            StorageMenu.open(player, storageService, menuHolder.page() - 1, g);
        } else if (slot == g.navNextSlot) {
            StorageMenu.open(player, storageService, menuHolder.page() + 1, g);
        }
    }

    private void refreshMenu(Player player, StorageMenuHolder menuHolder) {
        StorageMenu.open(player, storageService, menuHolder.page(), gui.get());
    }

    private static int countFreeInventorySpace(Player player, int requestedAmount) {
        int free = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item == null || item.getType().isAir()) {
                free += 64;
            }
        }
        return Math.min(free, requestedAmount);
    }
}
