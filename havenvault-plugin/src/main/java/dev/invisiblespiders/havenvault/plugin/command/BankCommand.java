package dev.invisiblespiders.havenvault.plugin.command;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.dialog.BankDialog;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class BankCommand implements CommandExecutor, TabCompleter {

    private final HavenVaultBankService bankService;
    private final HavenVaultStorageService storageService;
    private final HavenEconomyService economy;
    private final Supplier<UpgradeRegistry> upgradeRegistry;
    private final Supplier<GuiSettings.BankDialogSettings> dialogSettings;

    public BankCommand(
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        Supplier<UpgradeRegistry> upgradeRegistry,
        Supplier<GuiSettings.BankDialogSettings> dialogSettings
    ) {
        this.bankService = Objects.requireNonNull(bankService, "bankService");
        this.storageService = Objects.requireNonNull(storageService, "storageService");
        this.economy = economy;
        this.upgradeRegistry = Objects.requireNonNull(upgradeRegistry, "upgradeRegistry");
        this.dialogSettings = Objects.requireNonNull(dialogSettings, "dialogSettings");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cPlayers only.");
            return true;
        }
        if (args.length == 0) {
            BankDialog.show(player, bankService, storageService, economy, upgradeRegistry.get(), dialogSettings.get());
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "deposit"  -> handleDeposit(player, args);
            case "withdraw" -> handleWithdraw(player, args);
            case "balance"  -> handleBalance(player);
            default         -> player.sendMessage("§cUsage: /bank [deposit|withdraw|balance] [amount]");
        }
        return true;
    }

    private void handleDeposit(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage("§cUsage: /bank deposit <amount>");
            return;
        }
        BigDecimal amount = parseAmount(player, args[1]);
        if (amount == null) return;
        VaultResult<BankAccountView> result = bankService.deposit(player.getUniqueId(), amount);
        if (result.succeeded()) {
            result.value().ifPresent(acc ->
                player.sendMessage("§aDeposited §f" + amount.toPlainString()
                    + "§a. Bank balance: §f" + acc.balance().toPlainString()));
        } else {
            player.sendMessage("§cDeposit failed: " + result.message());
        }
    }

    private void handleWithdraw(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage("§cUsage: /bank withdraw <amount>");
            return;
        }
        BigDecimal amount = parseAmount(player, args[1]);
        if (amount == null) return;
        VaultResult<BankAccountView> result = bankService.withdraw(player.getUniqueId(), amount);
        if (result.succeeded()) {
            result.value().ifPresent(acc ->
                player.sendMessage("§aWithdrew §f" + amount.toPlainString()
                    + "§a. Bank balance: §f" + acc.balance().toPlainString()));
        } else {
            if (result.failure().filter(f -> f == VaultFailure.INSUFFICIENT_FUNDS).isPresent()) {
                player.sendMessage("§cInsufficient bank balance.");
            } else {
                player.sendMessage("§cWithdrawal failed: " + result.message());
            }
        }
    }

    private void handleBalance(Player player) {
        BankAccountView acc = bankService.account(player.getUniqueId());
        player.sendMessage("§6Bank balance: §f" + acc.balance().toPlainString()
            + " §7/ §f" + acc.balanceCap().toPlainString());
    }

    private static BigDecimal parseAmount(Player player, String raw) {
        try {
            BigDecimal amount = new BigDecimal(raw);
            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                player.sendMessage("§cAmount must be positive.");
                return null;
            }
            return amount;
        } catch (NumberFormatException e) {
            player.sendMessage("§cInvalid amount: " + raw);
            return null;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) return List.of();
        if (args.length == 1) {
            return List.of("deposit", "withdraw", "balance").stream()
                .filter(s -> s.startsWith(args[0].toLowerCase()))
                .toList();
        }
        return List.of();
    }
}
