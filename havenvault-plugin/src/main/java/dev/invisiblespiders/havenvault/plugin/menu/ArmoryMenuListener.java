package dev.invisiblespiders.havenvault.plugin.menu;

import dev.invisiblespiders.havenvault.api.model.ArmorySetView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.plugin.armory.ArmoryItemValidator;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

public final class ArmoryMenuListener implements Listener {

    private record PendingOverwrite(int slotIndex, long expiresAt) {}

    private final HavenVaultArmoryService armoryService;
    private final Supplier<ArmoryItemValidator> validator;
    private final Supplier<GuiSettings.ArmoryGui> gui;
    private final Messages messages;
    private final Map<UUID, PendingOverwrite> pendingOverwrites = new ConcurrentHashMap<>();

    public ArmoryMenuListener(
        HavenVaultArmoryService armoryService,
        Supplier<ArmoryItemValidator> validator,
        Supplier<GuiSettings.ArmoryGui> gui,
        Messages messages
    ) {
        this.armoryService = Objects.requireNonNull(armoryService, "armoryService");
        this.validator = Objects.requireNonNull(validator, "validator");
        this.gui = Objects.requireNonNull(gui, "gui");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof ArmoryMenuHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!player.getUniqueId().equals(holder.playerId())) return;

        GuiSettings.ArmoryGui g = gui.get();
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= GuiSettings.ArmoryGui.INVENTORY_SIZE) return;

        if (slot == g.closeSlot) {
            player.closeInventory();
            return;
        }

        int setIndex = -1;
        for (int i = 0; i < g.setSlots.size(); i++) {
            if (g.setSlots.get(i) == slot) { setIndex = i; break; }
        }
        if (setIndex < 0) return;

        List<ArmorySetView> sets = armoryService.sets(player.getUniqueId());
        if (setIndex >= sets.size()) return;

        ArmorySetView set = sets.get(setIndex);
        boolean shift = event.isShiftClick();

        if (set.occupied()) {
            if (shift) {
                // SHIFT+click occupied = equip-swap (move stored to player, current to inventory, clear slot)
                handleEquipSwap(player, set.slotIndex());
            } else {
                // LEFT+click occupied = save-over with confirm
                handleOverwriteConfirm(player, set);
            }
        } else {
            if (!shift) {
                // LEFT+click empty = save (move from player to slot)
                handleSave(player, set.slotIndex());
            }
        }

        ArmoryMenu.open(player, armoryService, g);
    }

    // ── Save to empty slot — removes equipment from player ───────────────────

    private void handleSave(Player player, int slotIndex) {
        ItemStack[] equipment = collectEquipment(player);
        Optional<String> error = validator.get().validate(equipment);
        if (error.isPresent()) {
            messages.send(player, "armory.save-invalid", "&cCannot save: {reason}",
                Map.of("reason", error.get()));
            return;
        }
        VaultResult<ArmorySetView> result = armoryService.saveSet(
            player.getUniqueId(), slotIndex, "", equipment);
        if (result.succeeded()) {
            removeEquipment(player);
            messages.send(player, "armory.save-success", "&aArmory set saved.");
        } else {
            messages.send(player, "armory.save-failed", "&cFailed to save: {reason}",
                Map.of("reason", result.message()));
        }
    }

    // ── Save-over occupied slot with pending confirm ──────────────────────────

    private void handleOverwriteConfirm(Player player, ArmorySetView set) {
        UUID id = player.getUniqueId();
        PendingOverwrite pending = pendingOverwrites.get(id);
        if (pending != null
                && pending.slotIndex() == set.slotIndex()
                && System.currentTimeMillis() < pending.expiresAt()) {
            pendingOverwrites.remove(id);
            handleSaveOver(player, set.slotIndex());
        } else {
            pendingOverwrites.put(id, new PendingOverwrite(
                set.slotIndex(), System.currentTimeMillis() + 30_000));
            messages.send(player, "armory.overwrite-confirm",
                "&eSlot is occupied. &fLeft-click again within 30s to overwrite and return the stored set to your inventory.");
        }
    }

    private void handleSaveOver(Player player, int slotIndex) {
        // Return existing stored set to player inventory
        VaultResult<ItemStack[]> existing = armoryService.loadEquipment(player.getUniqueId(), slotIndex);
        if (existing.succeeded()) {
            for (ItemStack item : existing.value().orElse(new ItemStack[0])) {
                returnItemToPlayer(player, item);
            }
        }
        // Now save current equipment over the slot
        ItemStack[] equipment = collectEquipment(player);
        Optional<String> error = validator.get().validate(equipment);
        if (error.isPresent()) {
            messages.send(player, "armory.save-invalid", "&cCannot save: {reason}",
                Map.of("reason", error.get()));
            return;
        }
        VaultResult<ArmorySetView> result = armoryService.saveSet(
            player.getUniqueId(), slotIndex, "", equipment);
        if (result.succeeded()) {
            removeEquipment(player);
            messages.send(player, "armory.overwrite-success",
                "&aSlot overwritten. Previous set returned to your inventory.");
        } else {
            messages.send(player, "armory.save-failed", "&cFailed to save: {reason}",
                Map.of("reason", result.message()));
        }
    }

    // ── Equip-swap: stored → player, current → inventory, clear slot ─────────

    private void handleEquipSwap(Player player, int slotIndex) {
        VaultResult<ItemStack[]> result = armoryService.loadEquipment(player.getUniqueId(), slotIndex);
        if (!result.succeeded()) {
            messages.send(player, "armory.equip-failed", "&cFailed to equip: {reason}",
                Map.of("reason", result.message()));
            return;
        }
        ItemStack[] stored = result.value().orElse(new ItemStack[0]);
        // Return currently worn items to inventory before equipping
        returnEquipmentToInventory(player);
        applyEquipment(player, stored);
        armoryService.clearSet(player.getUniqueId(), slotIndex);
        messages.send(player, "armory.equip-success", "&aArmory set equipped.");
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    public static ItemStack[] collectEquipment(Player player) {
        PlayerInventory inv = player.getInventory();
        ItemStack[] armor = inv.getArmorContents();
        ItemStack[] equipment = new ItemStack[6];
        // armor[] from Bukkit: [0]=boots [1]=leggings [2]=chestplate [3]=helmet
        equipment[0] = armor.length > 3 ? armor[3] : null;
        equipment[1] = armor.length > 2 ? armor[2] : null;
        equipment[2] = armor.length > 1 ? armor[1] : null;
        equipment[3] = armor.length > 0 ? armor[0] : null;
        equipment[4] = inv.getItemInMainHand();
        equipment[5] = inv.getItemInOffHand();
        return equipment;
    }

    public static void removeEquipment(Player player) {
        PlayerInventory inv = player.getInventory();
        inv.setArmorContents(new ItemStack[4]);
        inv.setItemInMainHand(null);
        inv.setItemInOffHand(null);
    }

    public static void returnEquipmentToInventory(Player player) {
        PlayerInventory inv = player.getInventory();
        ItemStack[] armor = inv.getArmorContents().clone();
        ItemStack main = cloneOrNull(inv.getItemInMainHand());
        ItemStack off = cloneOrNull(inv.getItemInOffHand());
        inv.setArmorContents(new ItemStack[4]);
        inv.setItemInMainHand(null);
        inv.setItemInOffHand(null);
        for (ItemStack item : armor) returnItemToPlayer(player, item);
        returnItemToPlayer(player, main);
        returnItemToPlayer(player, off);
    }

    private static ItemStack cloneOrNull(ItemStack item) {
        return isEmpty(item) ? null : item.clone();
    }

    private static void returnItemToPlayer(Player player, ItemStack item) {
        if (isEmpty(item)) return;
        Map<Integer, ItemStack> overflow = player.getInventory().addItem(item);
        overflow.values().forEach(drop ->
            player.getWorld().dropItemNaturally(player.getLocation(), drop));
    }

    private static boolean isEmpty(ItemStack item) {
        return item == null || item.getType() == Material.AIR;
    }

    public static void applyEquipment(Player player, ItemStack[] equipment) {
        PlayerInventory inv = player.getInventory();
        ItemStack[] armor = new ItemStack[4];
        if (equipment.length > 0) armor[3] = equipment[0]; // HELMET
        if (equipment.length > 1) armor[2] = equipment[1]; // CHESTPLATE
        if (equipment.length > 2) armor[1] = equipment[2]; // LEGGINGS
        if (equipment.length > 3) armor[0] = equipment[3]; // BOOTS
        inv.setArmorContents(armor);
        if (equipment.length > 4 && equipment[4] != null) inv.setItemInMainHand(equipment[4]);
        if (equipment.length > 5 && equipment[5] != null) inv.setItemInOffHand(equipment[5]);
    }
}
