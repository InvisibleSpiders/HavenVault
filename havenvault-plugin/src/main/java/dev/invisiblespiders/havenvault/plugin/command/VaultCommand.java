package dev.invisiblespiders.havenvault.plugin.command;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.backup.BackupManager;
import dev.invisiblespiders.havenvault.plugin.backup.BackupSystemResult;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeDefinition;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeEffect;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.dialog.VaultNavDialog;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.plugin.java.JavaPlugin;

public final class VaultCommand implements CommandExecutor, TabCompleter {

    private final JavaPlugin plugin;
    private final BackupManager backupManager;
    private final HavenVaultStorageService storageService;
    private final HavenVaultBankService bankService;
    private final HavenVaultArmoryService armoryService;
    private final Supplier<UpgradeRegistry> upgradeRegistry;
    private final Function<String, Optional<UUID>> playerResolver;

    public VaultCommand(
        JavaPlugin plugin,
        BackupManager backupManager,
        HavenVaultStorageService storageService,
        HavenVaultBankService bankService,
        HavenVaultArmoryService armoryService,
        Supplier<UpgradeRegistry> upgradeRegistry,
        Function<String, Optional<UUID>> playerResolver
    ) {
        this.plugin = plugin;
        this.backupManager = backupManager;
        this.storageService = storageService;
        this.bankService = bankService;
        this.armoryService = armoryService;
        this.upgradeRegistry = upgradeRegistry;
        this.playerResolver = playerResolver;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length >= 1 && args[0].equalsIgnoreCase("admin")) {
            return handleAdmin(sender, args);
        }
        if (sender instanceof org.bukkit.entity.Player player) {
            VaultNavDialog.show(player);
            return true;
        }
        sender.sendMessage("Usage: /hvault admin <storage|bank|armory|backup> ...");
        return true;
    }

    private boolean handleAdmin(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage("Usage: /hvault admin <storage|bank|armory|backup> ...");
            return true;
        }
        switch (args[1].toLowerCase()) {
            case "storage" -> handleAdminStorage(sender, args);
            case "bank"    -> handleAdminBank(sender, args);
            case "armory"  -> handleAdminArmory(sender, args);
            case "backup"  -> handleAdminBackup(sender, args);
            default        -> sender.sendMessage("Usage: /hvault admin <storage|bank|armory|backup> ...");
        }
        return true;
    }

    private void handleAdminStorage(CommandSender sender, String[] args) {
        if (!sender.hasPermission("havenvault.admin.storage")) {
            sender.sendMessage("You do not have permission to administer storage.");
            return;
        }
        if (args.length < 3) {
            sender.sendMessage("Usage: /vault admin storage <slots|slotcap> ...");
            return;
        }
        switch (args[2].toLowerCase()) {
            case "slots"   -> handleAdminStorageSlots(sender, args);
            case "slotcap" -> handleAdminStorageSlotcap(sender, args);
            default        -> sender.sendMessage("Usage: /vault admin storage <slots|slotcap> ...");
        }
    }

    private void handleAdminStorageSlots(CommandSender sender, String[] args) {
        if (args.length < 6) {
            sender.sendMessage("Usage: /vault admin storage slots <set|add|remove> <player> <amount>");
            return;
        }
        String subcommand = args[3].toLowerCase();
        String playerName = args[4];
        int amount;
        try {
            amount = Integer.parseInt(args[5]);
        } catch (NumberFormatException e) {
            sender.sendMessage("Amount must be a positive integer.");
            return;
        }
        if (amount < 0) {
            sender.sendMessage("Amount must be non-negative.");
            return;
        }
        Optional<UUID> playerId = playerResolver.apply(playerName);
        if (playerId.isEmpty()) {
            sender.sendMessage("Player not found: " + playerName);
            return;
        }
        switch (subcommand) {
            case "set" -> {
                VaultResult<Void> result = storageService.setSlotCount(playerId.get(), amount);
                if (result.succeeded()) {
                    sender.sendMessage("Set " + playerName + " storage slots to " + amount + ".");
                } else {
                    sender.sendMessage("Failed: " + failureText(result));
                }
            }
            case "add" -> {
                if (amount == 0) { sender.sendMessage("Amount must be greater than 0."); return; }
                VaultResult<Void> result = storageService.addSlots(playerId.get(), amount);
                if (result.succeeded()) {
                    sender.sendMessage("Added " + amount + " storage slot(s) to " + playerName + ".");
                } else {
                    sender.sendMessage("Failed: " + failureText(result));
                }
            }
            case "remove" -> {
                if (amount == 0) { sender.sendMessage("Amount must be greater than 0."); return; }
                boolean force = args.length > 6 && args[6].equalsIgnoreCase("--force");
                VaultResult<Void> result = storageService.removeSlots(playerId.get(), amount, force);
                if (result.succeeded()) {
                    sender.sendMessage("Removed " + amount + " storage slot(s) from " + playerName + ".");
                } else if (result.failure().isPresent()
                        && result.failure().get().name().equals("SLOT_OCCUPIED")) {
                    sender.sendMessage(playerName + " has occupied slots in the range. Use --force to delete.");
                } else {
                    sender.sendMessage("Failed: " + failureText(result));
                }
            }
            default -> sender.sendMessage("Usage: /vault admin storage slots <set|add|remove> <player> <amount>");
        }
    }

    private void handleAdminStorageSlotcap(CommandSender sender, String[] args) {
        if (args.length < 7 || !args[3].equalsIgnoreCase("set")) {
            sender.sendMessage("Usage: /vault admin storage slotcap set <player> <slot> <amount|unlimited>");
            return;
        }
        String playerName = args[4];
        int slotIndex;
        try {
            slotIndex = Integer.parseInt(args[5]);
        } catch (NumberFormatException e) {
            sender.sendMessage("Slot index must be a non-negative integer.");
            return;
        }
        if (slotIndex < 0) {
            sender.sendMessage("Slot index must be non-negative.");
            return;
        }
        Capacity capacity;
        String capArg = args[6];
        if (capArg.equalsIgnoreCase("unlimited")) {
            capacity = Capacity.unlimited();
        } else {
            long limit;
            try {
                limit = Long.parseLong(capArg);
            } catch (NumberFormatException e) {
                sender.sendMessage("Capacity must be a positive number or unlimited.");
                return;
            }
            if (limit <= 0) {
                sender.sendMessage("Capacity must be a positive number or unlimited.");
                return;
            }
            capacity = Capacity.limited(limit);
        }
        Optional<UUID> playerId = playerResolver.apply(playerName);
        if (playerId.isEmpty()) {
            sender.sendMessage("Player not found: " + playerName);
            return;
        }
        VaultResult<Void> result = storageService.setSlotCapacity(playerId.get(), slotIndex, capacity);
        if (result.succeeded()) {
            String capDisplay = capacity.isUnlimited() ? "unlimited"
                : String.valueOf(capacity.limit().getAsLong());
            sender.sendMessage("Set " + playerName + " slot " + slotIndex + " capacity to " + capDisplay + ".");
        } else {
            sender.sendMessage("Failed: " + failureText(result));
        }
    }

    private void handleAdminBank(CommandSender sender, String[] args) {
        if (!sender.hasPermission("havenvault.admin.bank")) {
            sender.sendMessage("You do not have permission to administer the bank.");
            return;
        }
        if (args.length < 3) {
            sender.sendMessage("Usage: /vault admin bank <cap|upgrade> ...");
            return;
        }
        switch (args[2].toLowerCase()) {
            case "cap"     -> handleAdminBankCap(sender, args);
            case "upgrade" -> handleAdminBankUpgrade(sender, args);
            default        -> sender.sendMessage("Usage: /vault admin bank <cap|upgrade> ...");
        }
    }

    private void handleAdminBankCap(CommandSender sender, String[] args) {
        if (args.length < 6 || !args[3].equalsIgnoreCase("set")) {
            sender.sendMessage("Usage: /vault admin bank cap set <player> <amount>");
            return;
        }
        String playerName = args[4];
        BigDecimal cap;
        try {
            cap = new BigDecimal(args[5]);
        } catch (NumberFormatException e) {
            sender.sendMessage("Amount must be a valid number.");
            return;
        }
        if (cap.compareTo(BigDecimal.ZERO) < 0) {
            sender.sendMessage("Cap must be non-negative.");
            return;
        }
        Optional<UUID> playerId = playerResolver.apply(playerName);
        if (playerId.isEmpty()) {
            sender.sendMessage("Player not found: " + playerName);
            return;
        }
        VaultResult<?> result = bankService.setBalanceCap(playerId.get(), cap);
        if (result.succeeded()) {
            sender.sendMessage("Set " + playerName + " bank cap to " + cap.toPlainString() + ".");
        } else {
            sender.sendMessage("Failed: " + failureText(result));
        }
    }

    private void handleAdminBankUpgrade(CommandSender sender, String[] args) {
        if (args.length < 5) {
            sender.sendMessage("Usage: /vault admin bank upgrade <player> <upgrade-id>");
            return;
        }
        String playerName = args[3];
        String upgradeId = args[4];
        UpgradeDefinition def = upgradeRegistry.get().find(upgradeId);
        if (def == null) {
            sender.sendMessage("Unknown upgrade: " + upgradeId);
            return;
        }
        Optional<UUID> playerId = playerResolver.apply(playerName);
        if (playerId.isEmpty()) {
            sender.sendMessage("Player not found: " + playerName);
            return;
        }
        for (UpgradeEffect effect : def.effects()) {
            effect.apply(playerId.get(), bankService, storageService);
        }
        VaultResult<?> record = bankService.recordUpgrade(playerId.get(), upgradeId);
        if (record.succeeded()) {
            sender.sendMessage("Granted upgrade " + upgradeId + " to " + playerName + ".");
        } else {
            sender.sendMessage("Failed to record upgrade: " + failureText(record));
        }
    }

    private void handleAdminArmory(CommandSender sender, String[] args) {
        if (!sender.hasPermission("havenvault.admin.armory")) {
            sender.sendMessage("You do not have permission to administer the armory.");
            return;
        }
        if (args.length < 3 || !args[2].equalsIgnoreCase("slots")) {
            sender.sendMessage("Usage: /vault admin armory slots <set|add|remove> <player> <amount>");
            return;
        }
        handleAdminArmorySlots(sender, args);
    }

    private void handleAdminArmorySlots(CommandSender sender, String[] args) {
        if (args.length < 6) {
            sender.sendMessage("Usage: /vault admin armory slots <set|add|remove> <player> <amount>");
            return;
        }
        String subcommand = args[3].toLowerCase();
        String playerName = args[4];
        int amount;
        try {
            amount = Integer.parseInt(args[5]);
        } catch (NumberFormatException e) {
            sender.sendMessage("Amount must be a positive integer.");
            return;
        }
        if (amount < 0) {
            sender.sendMessage("Amount must be non-negative.");
            return;
        }
        Optional<UUID> playerId = playerResolver.apply(playerName);
        if (playerId.isEmpty()) {
            sender.sendMessage("Player not found: " + playerName);
            return;
        }
        switch (subcommand) {
            case "set" -> {
                VaultResult<Void> result = armoryService.setSlotCount(playerId.get(), amount);
                if (result.succeeded()) {
                    sender.sendMessage("Set " + playerName + " armory slots to " + amount + ".");
                } else {
                    sender.sendMessage("Failed: " + failureText(result));
                }
            }
            case "add" -> {
                if (amount == 0) { sender.sendMessage("Amount must be greater than 0."); return; }
                VaultResult<Void> result = armoryService.addSlots(playerId.get(), amount);
                if (result.succeeded()) {
                    sender.sendMessage("Added " + amount + " armory slot(s) to " + playerName + ".");
                } else {
                    sender.sendMessage("Failed: " + failureText(result));
                }
            }
            case "remove" -> {
                if (amount == 0) { sender.sendMessage("Amount must be greater than 0."); return; }
                boolean force = args.length > 6 && args[6].equalsIgnoreCase("--force");
                VaultResult<Void> result = armoryService.removeSlots(playerId.get(), amount, force);
                if (result.succeeded()) {
                    sender.sendMessage("Removed " + amount + " armory slot(s) from " + playerName + ".");
                } else if (result.failure().isPresent()
                        && result.failure().get().name().equals("SLOT_OCCUPIED")) {
                    sender.sendMessage(playerName + " has occupied slots in the range. Use --force to delete.");
                } else {
                    sender.sendMessage("Failed: " + failureText(result));
                }
            }
            default -> sender.sendMessage("Usage: /vault admin armory slots <set|add|remove> <player> <amount>");
        }
    }

    private void handleAdminBackup(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage("Usage: /vault admin backup <create|list>");
            return;
        }
        switch (args[2].toLowerCase()) {
            case "create" -> runBackupCreate(sender);
            case "list"   -> runBackupList(sender);
            default       -> sender.sendMessage("Usage: /vault admin backup <create|list>");
        }
    }

    private void runBackupCreate(CommandSender sender) {
        if (!sender.hasPermission("havenvault.admin.backup")) {
            sender.sendMessage("You do not have permission to create backups.");
            return;
        }
        sender.sendMessage("Running manual backup...");
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            List<BackupSystemResult> results = backupManager.runManualBackup();
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                for (BackupSystemResult result : results) {
                    sender.sendMessage(formatBackupResult(result));
                }
            });
        });
    }

    private void runBackupList(CommandSender sender) {
        if (!sender.hasPermission("havenvault.admin.backup")) {
            sender.sendMessage("You do not have permission to list backups.");
            return;
        }
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            Map<String, List<String>> backups;
            try {
                backups = backupManager.listBackups();
            } catch (IOException e) {
                plugin.getServer().getScheduler().runTask(plugin, () ->
                    sender.sendMessage("Failed to list backups: " + e.getMessage()));
                return;
            }
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                for (Map.Entry<String, List<String>> entry : backups.entrySet()) {
                    List<String> files = entry.getValue();
                    if (files.isEmpty()) {
                        sender.sendMessage("[" + entry.getKey() + "] No backups.");
                    } else {
                        sender.sendMessage("[" + entry.getKey() + "] " + files.size()
                            + " backup(s): " + String.join(", ", files));
                    }
                }
            });
        });
    }

    private static String formatBackupResult(BackupSystemResult result) {
        return switch (result.status()) {
            case CREATED -> "[" + result.systemName() + "] Backup created.";
            case SKIPPED -> "[" + result.systemName() + "] Already backed up today.";
            case FAILED  -> "[" + result.systemName() + "] Backup failed: " + result.errorMessage();
        };
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) return filterPrefix(List.of("admin"), args[0]);
        if (!args[0].equalsIgnoreCase("admin")) return List.of();
        if (args.length == 2) return filterPrefix(List.of("storage", "bank", "armory", "backup"), args[1]);
        return switch (args[1].toLowerCase()) {
            case "backup"  -> completeBackup(args);
            case "storage" -> completeStorage(sender, args);
            case "bank"    -> completeBank(sender, args);
            case "armory"  -> completeArmory(sender, args);
            default        -> List.of();
        };
    }

    private List<String> completeBackup(String[] args) {
        if (args.length == 3) return filterPrefix(List.of("create", "list"), args[2]);
        return List.of();
    }

    private List<String> completeBank(CommandSender sender, String[] args) {
        if (!sender.hasPermission("havenvault.admin.bank")) return List.of();
        if (args.length == 3) return filterPrefix(List.of("cap", "upgrade"), args[2]);
        if (args.length == 4) {
            return switch (args[2].toLowerCase()) {
                case "cap" -> filterPrefix(List.of("set"), args[3]);
                case "upgrade" -> onlinePlayerNames(args[3]);
                default -> List.of();
            };
        }
        if (args.length == 5 && args[2].equalsIgnoreCase("upgrade")) {
            return upgradeRegistry.get().all().stream()
                .map(UpgradeDefinition::id)
                .filter(id -> id.startsWith(args[4].toLowerCase()))
                .toList();
        }
        return List.of();
    }

    private List<String> completeStorage(CommandSender sender, String[] args) {
        if (!sender.hasPermission("havenvault.admin.storage")) return List.of();
        if (args.length == 3) return filterPrefix(List.of("slots", "slotcap"), args[2]);
        return switch (args[2].toLowerCase()) {
            case "slots"   -> completeStorageSlots(args);
            case "slotcap" -> completeStorageSlotcap(args);
            default        -> List.of();
        };
    }

    private List<String> completeStorageSlots(String[] args) {
        if (args.length == 4) return filterPrefix(List.of("set", "add", "remove"), args[3]);
        if (args.length == 5) return onlinePlayerNames(args[4]);
        if (args.length == 7 && args[3].equalsIgnoreCase("remove")) {
            return filterPrefix(List.of("--force"), args[6]);
        }
        return List.of();
    }

    private List<String> completeStorageSlotcap(String[] args) {
        if (args.length == 4) return filterPrefix(List.of("set"), args[3]);
        if (args.length == 5) return onlinePlayerNames(args[4]);
        if (args.length == 7) return filterPrefix(List.of("unlimited"), args[6]);
        return List.of();
    }

    private List<String> completeArmory(CommandSender sender, String[] args) {
        if (!sender.hasPermission("havenvault.admin.armory")) return List.of();
        if (args.length == 3) return filterPrefix(List.of("slots"), args[2]);
        if (args.length == 4 && args[2].equalsIgnoreCase("slots")) {
            return filterPrefix(List.of("set", "add", "remove"), args[3]);
        }
        if (args.length == 5 && args[2].equalsIgnoreCase("slots")) return onlinePlayerNames(args[4]);
        if (args.length == 7 && args[2].equalsIgnoreCase("slots") && args[3].equalsIgnoreCase("remove")) {
            return filterPrefix(List.of("--force"), args[6]);
        }
        return List.of();
    }

    private List<String> onlinePlayerNames(String prefix) {
        return plugin.getServer().getOnlinePlayers().stream()
            .map(p -> p.getName())
            .filter(name -> name.toLowerCase().startsWith(prefix.toLowerCase()))
            .collect(Collectors.toList());
    }

    private static List<String> filterPrefix(List<String> options, String prefix) {
        return options.stream()
            .filter(s -> s.toLowerCase().startsWith(prefix.toLowerCase()))
            .collect(Collectors.toList());
    }

    private static String failureText(VaultResult<?> result) {
        String msg = result.message();
        if (!msg.isEmpty()) return msg;
        return result.failure().map(Enum::name).orElse("unknown error");
    }
}
