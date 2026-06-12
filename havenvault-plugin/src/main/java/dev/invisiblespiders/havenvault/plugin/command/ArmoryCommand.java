package dev.invisiblespiders.havenvault.plugin.command;

import dev.invisiblespiders.havenvault.api.model.ArmorySetView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.plugin.armory.ArmoryItemValidator;
import dev.invisiblespiders.havenvault.plugin.menu.ArmoryMenu;
import dev.invisiblespiders.havenvault.plugin.menu.ArmoryMenuListener;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class ArmoryCommand implements CommandExecutor, TabCompleter {

    private static final Pattern MAGIC_PATTERN   = Pattern.compile("&[kK]");
    private static final Pattern COLOR_PATTERN   = Pattern.compile("&[0-9a-fA-F]");
    private static final Pattern FORMAT_PATTERN  = Pattern.compile("&[lLmMnNoOrR]");
    private static final Pattern MM_TAG_PATTERN  = Pattern.compile("<[a-zA-Z/]");


    private final HavenVaultArmoryService armoryService;
    private final Supplier<ArmoryItemValidator> validator;
    private final Supplier<GuiSettings.ArmoryGui> gui;

    public ArmoryCommand(
        HavenVaultArmoryService armoryService,
        Supplier<ArmoryItemValidator> validator,
        Supplier<GuiSettings.ArmoryGui> gui
    ) {
        this.armoryService = Objects.requireNonNull(armoryService, "armoryService");
        this.validator = Objects.requireNonNull(validator, "validator");
        this.gui = Objects.requireNonNull(gui, "gui");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cPlayers only.");
            return true;
        }
        if (args.length == 0) {
            ArmoryMenu.open(player, armoryService, gui.get());
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "save"   -> handleSave(player, args);
            case "equip"  -> handleEquip(player, args);
            case "clear"  -> handleClear(player, args);
            case "rename" -> handleRename(player, args);
            default       -> player.sendMessage("§cUsage: /armory [save|equip|clear|rename] ...");
        }
        return true;
    }

    private void handleSave(Player player, String[] args) {
        String name = args.length >= 2 ? String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)) : "";
        List<ArmorySetView> sets = armoryService.sets(player.getUniqueId());
        Optional<ArmorySetView> emptySlot = sets.stream().filter(s -> !s.occupied()).findFirst();
        if (emptySlot.isEmpty()) {
            player.sendMessage("§cNo available armory slots.");
            return;
        }
        ItemStack[] equipment = ArmoryMenuListener.collectEquipment(player);
        Optional<String> error = validator.get().validate(equipment);
        if (error.isPresent()) {
            player.sendMessage("§cCannot save: " + error.get());
            return;
        }
        VaultResult<ArmorySetView> result = armoryService.saveSet(
            player.getUniqueId(), emptySlot.get().slotIndex(), name, equipment);
        if (result.succeeded()) {
            player.sendMessage("§aArmory set saved.");
        } else {
            player.sendMessage("§cFailed to save: " + result.message());
        }
    }

    private void handleEquip(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage("§cUsage: /armory equip <slot>");
            return;
        }
        ArmorySetView set = resolveDisplaySlot(player, args[1]);
        if (set == null) return;
        if (!set.occupied()) {
            player.sendMessage("§cSlot " + args[1] + " is empty.");
            return;
        }
        VaultResult<ItemStack[]> result = armoryService.loadEquipment(player.getUniqueId(), set.slotIndex());
        if (!result.succeeded()) {
            player.sendMessage("§cFailed to equip: " + result.message());
            return;
        }
        applyEquipment(player, result.value().orElse(new ItemStack[0]));
        player.sendMessage("§aArmory set equipped.");
    }

    private void handleClear(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage("§cUsage: /armory clear <slot>");
            return;
        }
        ArmorySetView set = resolveDisplaySlot(player, args[1]);
        if (set == null) return;
        VaultResult<ArmorySetView> result = armoryService.clearSet(player.getUniqueId(), set.slotIndex());
        if (result.succeeded()) {
            player.sendMessage("§aArmory slot cleared.");
        } else {
            player.sendMessage("§cFailed to clear: " + result.message());
        }
    }

    private void handleRename(Player player, String[] args) {
        if (args.length < 3) {
            player.sendMessage("§cUsage: /armory rename <slot> <name>");
            return;
        }
        ArmorySetView set = resolveDisplaySlot(player, args[1]);
        if (set == null) return;
        String name = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
        Optional<String> permError = checkRenameFormatting(player, name);
        if (permError.isPresent()) {
            player.sendMessage("§c" + permError.get());
            return;
        }
        VaultResult<ArmorySetView> result = armoryService.rename(player.getUniqueId(), set.slotIndex(), name);
        if (result.succeeded()) {
            player.sendMessage("§aArmory slot renamed to §f" + name + "§a.");
        } else {
            player.sendMessage("§cFailed to rename: " + result.message());
        }
    }

    private static Optional<String> checkRenameFormatting(Player player, String name) {
        if (MAGIC_PATTERN.matcher(name).find()
                && !player.hasPermission("havenvault.armory.rename.magic")) {
            return Optional.of("You don't have permission to use &k (magic/obfuscated) in set names.");
        }
        if (COLOR_PATTERN.matcher(name).find()
                && !player.hasPermission("havenvault.armory.rename.color")) {
            return Optional.of("You don't have permission to use color codes in set names.");
        }
        if (FORMAT_PATTERN.matcher(name).find()
                && !player.hasPermission("havenvault.armory.rename.format")) {
            return Optional.of("You don't have permission to use formatting codes in set names.");
        }
        if (MM_TAG_PATTERN.matcher(name).find()
                && !player.hasPermission("havenvault.armory.rename.minimessage")) {
            return Optional.of("You don't have permission to use MiniMessage formatting in set names.");
        }
        return Optional.empty();
    }

    /** Resolves 1-based display index from user input to the ArmorySetView, or sends an error and returns null. */
    private ArmorySetView resolveDisplaySlot(Player player, String raw) {
        int displayIndex;
        try {
            displayIndex = Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            player.sendMessage("§cSlot must be a number.");
            return null;
        }
        List<ArmorySetView> sets = armoryService.sets(player.getUniqueId());
        if (displayIndex < 1 || displayIndex > sets.size()) {
            player.sendMessage("§cInvalid slot: " + displayIndex + ". You have " + sets.size() + " slot(s).");
            return null;
        }
        return sets.get(displayIndex - 1);
    }

    private static void applyEquipment(Player player, ItemStack[] equipment) {
        var inv = player.getInventory();
        ItemStack[] armor = new ItemStack[4];
        if (equipment.length > 0) armor[3] = equipment[0];
        if (equipment.length > 1) armor[2] = equipment[1];
        if (equipment.length > 2) armor[1] = equipment[2];
        if (equipment.length > 3) armor[0] = equipment[3];
        inv.setArmorContents(armor);
        if (equipment.length > 4 && equipment[4] != null) inv.setItemInMainHand(equipment[4]);
        if (equipment.length > 5 && equipment[5] != null) inv.setItemInOffHand(equipment[5]);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) return List.of();
        if (args.length == 1) {
            return List.of("save", "equip", "clear", "rename").stream()
                .filter(s -> s.startsWith(args[0].toLowerCase()))
                .toList();
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase();
            if (sub.equals("equip") || sub.equals("clear") || sub.equals("rename")) {
                List<ArmorySetView> sets = armoryService.sets(player.getUniqueId());
                return java.util.stream.IntStream.rangeClosed(1, sets.size())
                    .mapToObj(Integer::toString)
                    .filter(s -> s.startsWith(args[1]))
                    .toList();
            }
        }
        return List.of();
    }
}
