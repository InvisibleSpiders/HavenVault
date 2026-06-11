package dev.invisiblespiders.havenvault.plugin.menu;

import dev.invisiblespiders.havenvault.api.model.ArmorySetView;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

public final class ArmoryMenu {

    private ArmoryMenu() {}

    public static void open(Player player, HavenVaultArmoryService armoryService, GuiSettings.ArmoryGui gui) {
        List<ArmorySetView> sets = armoryService.sets(player.getUniqueId());

        ArmoryMenuHolder holder = new ArmoryMenuHolder(player.getUniqueId());
        Inventory inv = Bukkit.createInventory(holder, GuiSettings.ArmoryGui.INVENTORY_SIZE, gui.title);
        holder.setInventory(inv);

        for (int i = 0; i < GuiSettings.ArmoryGui.INVENTORY_SIZE; i++) {
            inv.setItem(i, gui.filler.build());
        }

        inv.setItem(gui.infoSlot, gui.infoItem.build(Map.of("slot_count", String.valueOf(sets.size()))));
        inv.setItem(gui.closeSlot, gui.closeBtn.build());

        for (int i = 0; i < gui.setSlots.size(); i++) {
            int invSlot = gui.setSlots.get(i);
            if (i < sets.size()) {
                inv.setItem(invSlot, setItem(sets.get(i), i + 1, gui));
            } else {
                inv.setItem(invSlot, gui.noSlotFiller.build());
            }
        }

        player.openInventory(inv);
    }

    private static org.bukkit.inventory.ItemStack setItem(
        ArmorySetView set, int displayIndex, GuiSettings.ArmoryGui gui
    ) {
        if (set.occupied()) {
            String name = set.name().isEmpty() ? "Set " + displayIndex : set.name();
            return gui.occupiedSet.build(Map.of("set_name", name));
        }
        return gui.emptySet.build(Map.of("set_index", String.valueOf(displayIndex)));
    }
}
