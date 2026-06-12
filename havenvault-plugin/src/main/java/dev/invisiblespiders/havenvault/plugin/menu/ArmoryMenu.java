package dev.invisiblespiders.havenvault.plugin.menu;

import dev.invisiblespiders.havenvault.api.model.ArmorySetView;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class ArmoryMenu {

    private ArmoryMenu() {}

    public static void open(Player player, HavenVaultArmoryService armoryService, GuiSettings.ArmoryGui gui) {
        List<ArmorySetView> sets = armoryService.sets(player.getUniqueId());

        ArmoryMenuHolder holder = new ArmoryMenuHolder(player.getUniqueId());
        Inventory inv = Bukkit.createInventory(holder, GuiSettings.ArmoryGui.INVENTORY_SIZE, gui.title(player));
        holder.setInventory(inv);

        for (int i = 0; i < GuiSettings.ArmoryGui.INVENTORY_SIZE; i++) {
            inv.setItem(i, gui.filler.build(player));
        }

        inv.setItem(gui.infoSlot, gui.infoItem.build(player, Map.of("slot_count", String.valueOf(sets.size()))));
        inv.setItem(gui.closeSlot, gui.closeBtn.build(player));

        for (int i = 0; i < gui.setSlots.size(); i++) {
            int invSlot = gui.setSlots.get(i);
            if (i < sets.size()) {
                inv.setItem(invSlot, setItem(player, sets.get(i), i + 1, gui));
            } else {
                inv.setItem(invSlot, gui.noSlotFiller.build(player));
            }
        }

        player.openInventory(inv);
    }

    private static ItemStack setItem(Player player, ArmorySetView set, int displayIndex, GuiSettings.ArmoryGui gui) {
        if (set.occupied()) {
            String rawName = set.name().isEmpty() ? "Set " + displayIndex : set.name();
            // Build base item to get material, lore, and flags from the config template
            ItemStack item = gui.occupiedSet.build(player, Map.of("set_name", ""));
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                // Parse the template prefix/suffix (e.g. "&b" from "&b{set_name}")
                String template = gui.occupiedSet.name();
                int ph = template.indexOf("{set_name}");
                String prefix = ph >= 0 ? template.substring(0, ph) : template;
                String suffix = ph >= 0 ? template.substring(ph + "{set_name}".length()) : "";
                Component prefixComp = gui.component(player, prefix, Map.of());
                Component suffixComp = suffix.isEmpty() ? Component.empty()
                    : gui.component(player, suffix, Map.of());
                // Parse user-provided name: MiniMessage tags or legacy & codes
                meta.displayName(prefixComp.append(parseUserName(rawName)).append(suffixComp));
                item.setItemMeta(meta);
            }
            return item;
        }
        return gui.emptySet.build(player, Map.of("set_index", String.valueOf(displayIndex)));
    }

    private static Component parseUserName(String raw) {
        if (raw.contains("<") && raw.contains(">")) {
            try {
                return MiniMessage.miniMessage().deserialize(raw);
            } catch (Exception ignored) {}
        }
        return LegacyComponentSerializer.legacyAmpersand().deserialize(raw);
    }
}
