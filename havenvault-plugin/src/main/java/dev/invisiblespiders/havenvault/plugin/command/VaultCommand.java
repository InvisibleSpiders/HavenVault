package dev.invisiblespiders.havenvault.plugin.command;

import dev.invisiblespiders.havenvault.plugin.backup.BackupManager;
import dev.invisiblespiders.havenvault.plugin.backup.BackupSystemResult;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

public final class VaultCommand implements CommandExecutor {

    private final JavaPlugin plugin;
    private final BackupManager backupManager;

    public VaultCommand(JavaPlugin plugin, BackupManager backupManager) {
        this.plugin = plugin;
        this.backupManager = backupManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length >= 2 && args[0].equalsIgnoreCase("admin")) {
            return handleAdmin(sender, args);
        }
        sender.sendMessage("Usage: /vault admin backup <create|list>");
        return true;
    }

    private boolean handleAdmin(CommandSender sender, String[] args) {
        if (args.length < 3 || !args[1].equalsIgnoreCase("backup")) {
            sender.sendMessage("Usage: /vault admin backup <create|list>");
            return true;
        }
        String subcommand = args[2].toLowerCase();
        switch (subcommand) {
            case "create" -> runBackupCreate(sender);
            case "list" -> runBackupList(sender);
            default -> sender.sendMessage("Usage: /vault admin backup <create|list>");
        }
        return true;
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
                    sender.sendMessage(formatResult(result));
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
                        sender.sendMessage("[" + entry.getKey() + "] " + files.size() + " backup(s): " +
                            String.join(", ", files));
                    }
                }
            });
        });
    }

    private static String formatResult(BackupSystemResult result) {
        return switch (result.status()) {
            case CREATED -> "[" + result.systemName() + "] Backup created.";
            case SKIPPED -> "[" + result.systemName() + "] Already backed up today.";
            case FAILED -> "[" + result.systemName() + "] Backup failed: " + result.errorMessage();
        };
    }
}
