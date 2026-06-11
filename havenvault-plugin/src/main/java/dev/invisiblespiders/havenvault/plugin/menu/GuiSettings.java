package dev.invisiblespiders.havenvault.plugin.menu;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class GuiSettings {

    public final StorageGui storage;
    public final ArmoryGui armory;

    private GuiSettings(StorageGui storage, ArmoryGui armory) {
        this.storage = storage;
        this.armory = armory;
    }

    public static GuiSettings from(FileConfiguration config) {
        ConfigurationSection gui = config.getConfigurationSection("gui");
        ConfigurationSection storageSec = gui != null ? gui.getConfigurationSection("storage") : null;
        ConfigurationSection armorySec  = gui != null ? gui.getConfigurationSection("armory")  : null;
        return new GuiSettings(StorageGui.from(storageSec), ArmoryGui.from(armorySec));
    }

    // ──────────── ButtonConfig ────────────

    public record ButtonConfig(
        Material material,
        String name,
        List<String> lore,
        int customModelData,
        boolean glow,
        boolean hideTooltip,
        Set<ItemFlag> itemFlags
    ) {

        public static ButtonConfig from(
            ConfigurationSection sec, Material defMat, String defName, List<String> defLore
        ) {
            if (sec == null) return new ButtonConfig(defMat, defName, defLore, 0, false, false, Set.of());
            Material mat = Material.matchMaterial(sec.getString("material", defMat.name()));
            if (mat == null) mat = defMat;
            List<String> cfgLore = sec.getStringList("lore");
            int cmd = sec.getInt("custom-model-data", 0);
            boolean glow = sec.getBoolean("glow", false);
            boolean hideTooltip = sec.getBoolean("hide-tooltip", false);
            Set<ItemFlag> flags = sec.getStringList("item-flags").stream()
                .map(s -> {
                    try { return ItemFlag.valueOf(s.toUpperCase()); }
                    catch (IllegalArgumentException e) { return null; }
                })
                .filter(f -> f != null)
                .collect(Collectors.toUnmodifiableSet());
            return new ButtonConfig(
                mat,
                sec.getString("name", defName),
                cfgLore.isEmpty() ? defLore : cfgLore,
                cmd,
                glow,
                hideTooltip,
                flags
            );
        }

        public ItemStack build(Map<String, String> vars) {
            return buildWith(material, vars);
        }

        public ItemStack buildWith(Material overrideMaterial, Map<String, String> vars) {
            ItemStack item = new ItemStack(overrideMaterial);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(color(replace(name, vars)));
                List<String> resolved = lore.stream()
                    .map(line -> color(replace(line, vars)))
                    .toList();
                if (!resolved.isEmpty()) meta.setLore(resolved);
                if (customModelData > 0) meta.setCustomModelData(customModelData);
                if (glow) meta.setEnchantmentGlintOverride(true);
                if (hideTooltip) meta.setHideTooltip(true);
                if (!itemFlags.isEmpty()) meta.addItemFlags(itemFlags.toArray(new ItemFlag[0]));
                item.setItemMeta(meta);
            }
            return item;
        }

        public ItemStack build() {
            return build(Map.of());
        }
    }

    // ──────────── StorageGui ────────────

    public static final class StorageGui {

        public static final int SLOTS_PER_PAGE = 45;
        static final int INVENTORY_SIZE = 54;

        public final String titleTemplate;
        public final ButtonConfig filler;
        public final ButtonConfig emptySlot;
        public final ButtonConfig slotItem;
        public final int navPrevSlot;
        public final ButtonConfig navPrev;
        public final int navNextSlot;
        public final ButtonConfig navNext;

        public StorageGui(
            String titleTemplate, ButtonConfig filler, ButtonConfig emptySlot, ButtonConfig slotItem,
            int navPrevSlot, ButtonConfig navPrev, int navNextSlot, ButtonConfig navNext
        ) {
            this.titleTemplate = titleTemplate;
            this.filler = filler;
            this.emptySlot = emptySlot;
            this.slotItem = slotItem;
            this.navPrevSlot = navPrevSlot;
            this.navPrev = navPrev;
            this.navNextSlot = navNextSlot;
            this.navNext = navNext;
        }

        public String title(int page, int totalPages) {
            return color(replace(titleTemplate, Map.of(
                "page", String.valueOf(page),
                "total_pages", String.valueOf(totalPages)
            )));
        }

        public static StorageGui from(ConfigurationSection sec) {
            String title = sec != null
                ? sec.getString("title", "Storage (Page {page}/{total_pages})")
                : "Storage (Page {page}/{total_pages})";
            int prevSlot = sec != null ? sec.getInt("nav-prev.slot", 45) : 45;
            int nextSlot = sec != null ? sec.getInt("nav-next.slot", 53) : 53;
            return new StorageGui(
                title,
                ButtonConfig.from(sec(sec, "filler"),
                    Material.GRAY_STAINED_GLASS_PANE, " ", List.of()),
                ButtonConfig.from(sec(sec, "empty-slot"),
                    Material.LIGHT_BLUE_STAINED_GLASS_PANE, "&7Available Slot",
                    List.of("&eShift-click &7to deposit an item here")),
                ButtonConfig.from(sec(sec, "slot-item"),
                    Material.PAPER, "{item_name} — {quantity} stored",
                    List.of("Capacity: {capacity}", "Shift-click to withdraw")),
                prevSlot,
                ButtonConfig.from(sec(sec, "nav-prev"),
                    Material.ARROW, "Previous Page", List.of()),
                nextSlot,
                ButtonConfig.from(sec(sec, "nav-next"),
                    Material.ARROW, "Next Page", List.of())
            );
        }
    }

    // ──────────── ArmoryGui ────────────

    public static final class ArmoryGui {

        static final int INVENTORY_SIZE = 54;
        public static final List<Integer> DEFAULT_SET_SLOTS =
            List.of(21, 22, 23, 30, 31, 32, 39, 40, 41);

        public final String title;
        public final int infoSlot;
        public final int closeSlot;
        public final List<Integer> setSlots;
        public final ButtonConfig filler;
        public final ButtonConfig noSlotFiller;
        public final ButtonConfig closeBtn;
        public final ButtonConfig infoItem;
        public final ButtonConfig occupiedSet;
        public final ButtonConfig emptySet;

        public ArmoryGui(
            String title, int infoSlot, int closeSlot, List<Integer> setSlots,
            ButtonConfig filler, ButtonConfig noSlotFiller, ButtonConfig closeBtn,
            ButtonConfig infoItem, ButtonConfig occupiedSet, ButtonConfig emptySet
        ) {
            this.title = color(title);
            this.infoSlot = infoSlot;
            this.closeSlot = closeSlot;
            this.setSlots = setSlots;
            this.filler = filler;
            this.noSlotFiller = noSlotFiller;
            this.closeBtn = closeBtn;
            this.infoItem = infoItem;
            this.occupiedSet = occupiedSet;
            this.emptySet = emptySet;
        }

        public static ArmoryGui from(ConfigurationSection sec) {
            List<Integer> slots = DEFAULT_SET_SLOTS;
            if (sec != null && sec.contains("set-slots")) {
                List<Integer> cfg = sec.getIntegerList("set-slots");
                if (!cfg.isEmpty()) slots = cfg;
            }
            return new ArmoryGui(
                sec != null ? sec.getString("title", "&5Armory") : "&5Armory",
                sec != null ? sec.getInt("info-slot", 4) : 4,
                sec != null ? sec.getInt("close-slot", 49) : 49,
                slots,
                ButtonConfig.from(sec(sec, "filler"),
                    Material.GRAY_STAINED_GLASS_PANE, " ", List.of()),
                ButtonConfig.from(sec(sec, "no-slot-filler"),
                    Material.BLACK_STAINED_GLASS_PANE, " ", List.of()),
                ButtonConfig.from(sec(sec, "close-button"),
                    Material.BARRIER, "&cClose", List.of()),
                ButtonConfig.from(sec(sec, "info-item"),
                    Material.ARMOR_STAND, "&5&lArmory", List.of("&7Slots: &f{slot_count}")),
                ButtonConfig.from(sec(sec, "occupied-set"),
                    Material.IRON_CHESTPLATE, "&b{set_name}",
                    List.of("&eLeft-click &7to equip", "&cShift-click &7to clear")),
                ButtonConfig.from(sec(sec, "empty-set"),
                    Material.GRAY_WOOL, "&7Empty Slot {set_index}",
                    List.of("&eClick &7to save current gear"))
            );
        }
    }

    // ──────────── Utilities ────────────

    static String replace(String text, Map<String, String> vars) {
        String result = text;
        for (var entry : vars.entrySet()) {
            result = result.replace("{" + entry.getKey() + "}", entry.getValue());
        }
        return result;
    }

    static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    private static ConfigurationSection sec(ConfigurationSection parent, String key) {
        return parent != null ? parent.getConfigurationSection(key) : null;
    }
}
