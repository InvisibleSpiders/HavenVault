package dev.invisiblespiders.havenvault.plugin.menu;

import dev.invisiblespiders.havenvault.api.model.ArmorySetView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.plugin.armory.ArmoryItemValidator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

public final class ArmoryMenuListener implements Listener {

    private final HavenVaultArmoryService armoryService;
    private final Supplier<ArmoryItemValidator> validator;
    private final Supplier<GuiSettings.ArmoryGui> gui;

    public ArmoryMenuListener(
        HavenVaultArmoryService armoryService,
        Supplier<ArmoryItemValidator> validator,
        Supplier<GuiSettings.ArmoryGui> gui
    ) {
        this.armoryService = Objects.requireNonNull(armoryService, "armoryService");
        this.validator = Objects.requireNonNull(validator, "validator");
        this.gui = Objects.requireNonNull(gui, "gui");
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
                handleClear(player, set.slotIndex());
            } else {
                handleEquip(player, set.slotIndex());
            }
        } else {
            if (!shift) {
                handleSave(player, set.slotIndex());
            }
        }

        ArmoryMenu.open(player, armoryService, g);
    }

    private void handleSave(Player player, int slotIndex) {
        ItemStack[] equipment = collectEquipment(player);
        Optional<String> error = validator.get().validate(equipment);
        if (error.isPresent()) {
            player.sendMessage("§cCannot save: " + error.get());
            return;
        }
        VaultResult<ArmorySetView> result = armoryService.saveSet(
            player.getUniqueId(), slotIndex, "", equipment);
        if (result.succeeded()) {
            player.sendMessage("§aArmory set saved.");
        } else {
            player.sendMessage("§cFailed to save: " + result.message());
        }
    }

    private void handleEquip(Player player, int slotIndex) {
        VaultResult<ItemStack[]> result = armoryService.loadEquipment(player.getUniqueId(), slotIndex);
        if (!result.succeeded()) {
            player.sendMessage("§cFailed to equip: " + result.message());
            return;
        }
        applyEquipment(player, result.value().orElse(new ItemStack[0]));
        player.sendMessage("§aArmory set equipped.");
    }

    private void handleClear(Player player, int slotIndex) {
        VaultResult<ArmorySetView> result = armoryService.clearSet(player.getUniqueId(), slotIndex);
        if (result.succeeded()) {
            player.sendMessage("§aArmory set cleared.");
        } else {
            player.sendMessage("§cFailed to clear: " + result.message());
        }
    }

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

    private static void applyEquipment(Player player, ItemStack[] equipment) {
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
