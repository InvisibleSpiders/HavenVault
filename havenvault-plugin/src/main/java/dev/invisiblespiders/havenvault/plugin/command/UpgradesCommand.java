package dev.invisiblespiders.havenvault.plugin.command;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.dialog.UpgradesDialog;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class UpgradesCommand implements CommandExecutor, TabCompleter {

    private final HavenVaultBankService bankService;
    private final HavenVaultStorageService storageService;
    private final HavenEconomyService economy;
    private final Supplier<UpgradeRegistry> upgradeRegistry;

    public UpgradesCommand(
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        Supplier<UpgradeRegistry> upgradeRegistry
    ) {
        this.bankService = Objects.requireNonNull(bankService, "bankService");
        this.storageService = Objects.requireNonNull(storageService, "storageService");
        this.economy = economy;
        this.upgradeRegistry = Objects.requireNonNull(upgradeRegistry, "upgradeRegistry");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cPlayers only.");
            return true;
        }
        UpgradesDialog.show(player, bankService, storageService, economy, upgradeRegistry.get());
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }
}
