package dev.invisiblespiders.havenvault.plugin.command;

import dev.invisiblespiders.havenvault.api.model.ArmorySetView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.plugin.armory.ArmoryItemValidator;
import dev.invisiblespiders.havenvault.plugin.menu.ArmoryMenu;
import dev.invisiblespiders.havenvault.plugin.menu.ArmoryMenuListener;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import java.util.List;
import java.util.Map;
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
    private final Messages messages;

    public ArmoryCommand(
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

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player.players-only", "&cPlayers only.");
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
            default       -> messages.send(player, "armory.usage", "&cUsage: /armory [save|equip|clear|rename] ...");
        }
        return true;
    }

    private void handleSave(Player player, String[] args) {
        String name = args.length >= 2 ? String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)) : "";
        List<ArmorySetView> sets = armoryService.sets(player.getUniqueId());
        Optional<ArmorySetView> emptySlot = sets.stream().filter(s -> !s.occupied()).findFirst();
        if (emptySlot.isEmpty()) {
            messages.send(player, "armory.no-slots", "&cNo available armory slots.");
            return;
        }
        ItemStack[] equipment = ArmoryMenuListener.collectEquipment(player);
        Optional<String> error = validator.get().validate(equipment);
        if (error.isPresent()) {
            messages.send(player, "armory.save-invalid", "&cCannot save: {reason}",
                Map.of("reason", error.get()));
            return;
        }
        VaultResult<ArmorySetView> result = armoryService.saveSet(
            player.getUniqueId(), emptySlot.get().slotIndex(), name, equipment);
        if (result.succeeded()) {
            ArmoryMenuListener.removeEquipment(player);
            messages.send(player, "armory.save-success", "&aArmory set saved.");
        } else {
            messages.send(player, "armory.save-failed", "&cFailed to save: {reason}",
                Map.of("reason", result.message()));
        }
    }

    private void handleEquip(Player player, String[] args) {
        if (args.length < 2) {
            messages.send(player, "armory.equip-usage", "&cUsage: /armory equip <slot>");
            return;
        }
        ArmorySetView set = resolveDisplaySlot(player, args[1]);
        if (set == null) return;
        if (!set.occupied()) {
            messages.send(player, "armory.slot-empty", "&cSlot {slot} is empty.",
                Map.of("slot", args[1]));
            return;
        }
        VaultResult<ItemStack[]> result = armoryService.loadEquipment(player.getUniqueId(), set.slotIndex());
        if (!result.succeeded()) {
            messages.send(player, "armory.equip-failed", "&cFailed to equip: {reason}",
                Map.of("reason", result.message()));
            return;
        }
        ArmoryMenuListener.returnEquipmentToInventory(player);
        VaultResult<ArmorySetView> clearResult = armoryService.clearSet(player.getUniqueId(), set.slotIndex());
        if (!clearResult.succeeded()) {
            messages.send(player, "armory.equip-clear-failed", "&cFailed to clear equipped set: {reason}",
                Map.of("reason", clearResult.message()));
            return;
        }
        ArmoryMenuListener.applyEquipment(player, result.value().orElse(new ItemStack[0]));
        messages.send(player, "armory.equip-success", "&aArmory set equipped.");
    }

    private void handleClear(Player player, String[] args) {
        if (args.length < 2) {
            messages.send(player, "armory.clear-usage", "&cUsage: /armory clear <slot>");
            return;
        }
        ArmorySetView set = resolveDisplaySlot(player, args[1]);
        if (set == null) return;
        VaultResult<ArmorySetView> result = armoryService.clearSet(player.getUniqueId(), set.slotIndex());
        if (result.succeeded()) {
            messages.send(player, "armory.clear-success", "&aArmory slot cleared.");
        } else {
            messages.send(player, "armory.clear-failed", "&cFailed to clear: {reason}",
                Map.of("reason", result.message()));
        }
    }

    private void handleRename(Player player, String[] args) {
        if (args.length < 3) {
            messages.send(player, "armory.rename-usage", "&cUsage: /armory rename <slot> <name>");
            return;
        }
        ArmorySetView set = resolveDisplaySlot(player, args[1]);
        if (set == null) return;
        String name = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
        Optional<String> permError = checkRenameFormatting(player, name);
        if (permError.isPresent()) {
            messages.send(player, "armory.rename-format-denied", "&c{reason}",
                Map.of("reason", permError.get()));
            return;
        }
        VaultResult<ArmorySetView> result = armoryService.rename(player.getUniqueId(), set.slotIndex(), name);
        if (result.succeeded()) {
            messages.send(player, "armory.rename-success", "&aArmory slot renamed to &f{name}&a.",
                Map.of("name", name));
        } else {
            messages.send(player, "armory.rename-failed", "&cFailed to rename: {reason}",
                Map.of("reason", result.message()));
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
            messages.send(player, "armory.slot-number", "&cSlot must be a number.");
            return null;
        }
        List<ArmorySetView> sets = armoryService.sets(player.getUniqueId());
        if (displayIndex < 1 || displayIndex > sets.size()) {
            messages.send(player, "armory.slot-invalid", "&cInvalid slot: {slot}. You have {slots} slot(s).",
                Map.of("slot", String.valueOf(displayIndex), "slots", String.valueOf(sets.size())));
            return null;
        }
        return sets.get(displayIndex - 1);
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
