package dev.invisiblespiders.havenvault.plugin.menu;

import dev.invisiblespiders.havenvault.api.model.ArmorySetView;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class ArmoryMenu {

    static final int INVENTORY_SIZE = 54;
    static final int INFO_SLOT = 4;
    static final int CLOSE_SLOT = 49;

    // 3×3 centered grid: rows 2-4, cols 3-5
    static final int[] SET_SLOTS = {21, 22, 23, 30, 31, 32, 39, 40, 41};

    private ArmoryMenu() {}

    public static void open(Player player, HavenVaultArmoryService armoryService) {
        List<ArmorySetView> sets = armoryService.sets(player.getUniqueId());

        ArmoryMenuHolder holder = new ArmoryMenuHolder(player.getUniqueId());
        Inventory inventory = Bukkit.createInventory(holder, INVENTORY_SIZE, "§5Armory");
        holder.setInventory(inventory);

        for (int i = 0; i < INVENTORY_SIZE; i++) {
            inventory.setItem(i, buildFiller());
        }

        inventory.setItem(INFO_SLOT, buildInfoItem(sets.size()));
        inventory.setItem(CLOSE_SLOT, buildCloseItem());

        for (int i = 0; i < Math.min(sets.size(), SET_SLOTS.length); i++) {
            inventory.setItem(SET_SLOTS[i], buildSetItem(sets.get(i), i + 1));
        }

        for (int i = sets.size(); i < SET_SLOTS.length; i++) {
            inventory.setItem(SET_SLOTS[i], buildNoSlotFiller());
        }

        player.openInventory(inventory);
    }

    static ItemStack buildSetItem(ArmorySetView set, int displayIndex) {
        if (set.occupied()) {
            ItemStack item = new ItemStack(Material.IRON_CHESTPLATE);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                String name = set.name().isEmpty() ? "Set " + displayIndex : set.name();
                meta.setDisplayName("§b" + name);
                meta.setLore(List.of(
                    "§eLeft-click §7to equip",
                    "§cShift-click §7to clear"
                ));
                item.setItemMeta(meta);
            }
            return item;
        } else {
            ItemStack item = new ItemStack(Material.GRAY_WOOL);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName("§7Empty Slot " + displayIndex);
                meta.setLore(List.of("§eClick §7to save current gear"));
                item.setItemMeta(meta);
            }
            return item;
        }
    }

    private static ItemStack buildInfoItem(int slotCount) {
        ItemStack item = new ItemStack(Material.ARMOR_STAND);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§5§lArmory");
            meta.setLore(List.of("§7Slots: §f" + slotCount));
            item.setItemMeta(meta);
        }
        return item;
    }

    static ItemStack buildFiller() {
        ItemStack item = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(" ");
            item.setItemMeta(meta);
        }
        return item;
    }

    private static ItemStack buildNoSlotFiller() {
        ItemStack item = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(" ");
            item.setItemMeta(meta);
        }
        return item;
    }

    private static ItemStack buildCloseItem() {
        ItemStack item = new ItemStack(Material.BARRIER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§cClose");
            item.setItemMeta(meta);
        }
        return item;
    }
}
