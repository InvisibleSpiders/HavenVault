package dev.invisiblespiders.havenvault.plugin.command;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.MoneyFormatter;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimChunkUpgradeService;
import dev.invisiblespiders.havenvault.plugin.dialog.BankDialog;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankHistorySettings;
import dev.invisiblespiders.havenvault.plugin.service.ServerBankService;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    private final HavenVaultArmoryService armoryService;
    private final HavenEconomyService economy;
    private final MoneyFormatter moneyFormatter;
    private final Supplier<UpgradeRegistry> upgradeRegistry;
    private final ServerBankService serverBankService;
    private final Supplier<GuiSettings.BankDialogSettings> dialogSettings;
    private final Supplier<GuiSettings.ServerBankDialogSettings> serverBankDialogSettings;
    private final Supplier<ServerBankHistorySettings> serverBankHistorySettings;
    private final Messages messages;
    private final ClaimChunkUpgradeService claimUpgradeService;

    public BankCommand(
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        MoneyFormatter moneyFormatter,
        Supplier<UpgradeRegistry> upgradeRegistry,
        Supplier<GuiSettings.BankDialogSettings> dialogSettings,
        Messages messages
    ) {
        this(bankService, storageService, economy, moneyFormatter, upgradeRegistry,
            null, null, dialogSettings, null, null, messages, null);
    }

    public BankCommand(
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        MoneyFormatter moneyFormatter,
        Supplier<UpgradeRegistry> upgradeRegistry,
        ServerBankService serverBankService,
        HavenVaultArmoryService armoryService,
        Supplier<GuiSettings.BankDialogSettings> dialogSettings,
        Supplier<GuiSettings.ServerBankDialogSettings> serverBankDialogSettings,
        Supplier<ServerBankHistorySettings> serverBankHistorySettings,
        Messages messages,
        ClaimChunkUpgradeService claimUpgradeService
    ) {
        this.bankService = Objects.requireNonNull(bankService, "bankService");
        this.storageService = Objects.requireNonNull(storageService, "storageService");
        this.armoryService = armoryService;
        this.economy = economy;
        this.moneyFormatter = Objects.requireNonNull(moneyFormatter, "moneyFormatter");
        this.upgradeRegistry = Objects.requireNonNull(upgradeRegistry, "upgradeRegistry");
        this.serverBankService = serverBankService;
        this.dialogSettings = Objects.requireNonNull(dialogSettings, "dialogSettings");
        this.serverBankDialogSettings = serverBankDialogSettings;
        this.serverBankHistorySettings = serverBankHistorySettings;
        this.messages = Objects.requireNonNull(messages, "messages");
        this.claimUpgradeService = claimUpgradeService;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player.players-only", "&cPlayers only.");
            return true;
        }
        if (args.length == 0) {
            BankDialog.show(player, bankService, storageService, economy, moneyFormatter,
                upgradeRegistry.get(), serverBankService, armoryService, dialogSettings.get(),
                serverBankDialogSettings != null ? serverBankDialogSettings.get() : null,
                serverBankHistorySettings != null ? serverBankHistorySettings.get() : ServerBankHistorySettings.defaults(),
                messages, claimUpgradeService);
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "deposit"  -> handleDeposit(player, args);
            case "withdraw" -> handleWithdraw(player, args);
            case "balance"  -> handleBalance(player);
            default         -> messages.send(player, "bank.usage", "&cUsage: /bank [deposit|withdraw|balance] [amount]");
        }
        return true;
    }

    private void handleDeposit(Player player, String[] args) {
        if (args.length < 2) {
            messages.send(player, "bank.deposit-usage", "&cUsage: /bank deposit <amount>");
            return;
        }
        BigDecimal amount = parseAmount(player, args[1]);
        if (amount == null) return;
        VaultResult<BankAccountView> result = bankService.deposit(player.getUniqueId(), amount);
        if (result.succeeded()) {
            result.value().ifPresent(acc ->
                messages.send(player, "bank.deposit-success",
                    "&aDeposited &f{amount}&a. Bank Balance: &f{balance}",
                    moneyVars("amount", amount, "balance", acc.balance())));
        } else {
            messages.send(player, "bank.deposit-failed", "&cDeposit failed: {reason}",
                Map.of("reason", result.message()));
        }
    }

    private void handleWithdraw(Player player, String[] args) {
        if (args.length < 2) {
            messages.send(player, "bank.withdraw-usage", "&cUsage: /bank withdraw <amount>");
            return;
        }
        BigDecimal amount = parseAmount(player, args[1]);
        if (amount == null) return;
        VaultResult<BankAccountView> result = bankService.withdraw(player.getUniqueId(), amount);
        if (result.succeeded()) {
            result.value().ifPresent(acc ->
                messages.send(player, "bank.withdraw-success",
                    "&aWithdrew &f{amount}&a. Bank Balance: &f{balance}",
                    moneyVars("amount", amount, "balance", acc.balance())));
        } else {
            if (result.failure().filter(f -> f == VaultFailure.INSUFFICIENT_FUNDS).isPresent()) {
                messages.send(player, "bank.insufficient-balance", "&cInsufficient Bank Balance.");
            } else {
                messages.send(player, "bank.withdraw-failed", "&cWithdrawal failed: {reason}",
                    Map.of("reason", result.message()));
            }
        }
    }

    private void handleBalance(Player player) {
        BankAccountView acc = bankService.account(player.getUniqueId());
        messages.send(player, "bank.balance", "&6Bank Balance: &f{balance} &7/ &f{cap}",
            moneyVars("balance", acc.balance(), "cap", acc.balanceCap()));
    }

    private Map<String, String> moneyVars(
        String firstKey, BigDecimal firstAmount, String secondKey, BigDecimal secondAmount
    ) {
        Map<String, String> vars = new HashMap<>();
        moneyFormatter.putVars(vars, firstKey, firstAmount);
        moneyFormatter.putVars(vars, secondKey, secondAmount);
        return vars;
    }

    private BigDecimal parseAmount(Player player, String raw) {
        try {
            BigDecimal amount = new BigDecimal(raw);
            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                messages.send(player, "bank.amount-positive", "&cAmount must be positive.");
                return null;
            }
            return amount;
        } catch (NumberFormatException e) {
            messages.send(player, "bank.invalid-amount", "&cInvalid amount: {amount}",
                Map.of("amount", raw));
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
