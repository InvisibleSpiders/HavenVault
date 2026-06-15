package dev.invisiblespiders.havenvault.plugin.command;

import dev.invisiblespiders.havenvault.api.model.Capacity;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.backup.BackupManager;
import dev.invisiblespiders.havenvault.plugin.backup.BackupSystemResult;
import dev.invisiblespiders.havenvault.plugin.bank.MoneyFormatter;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeDefinition;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeContext;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeEffect;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimLimitService;
import dev.invisiblespiders.havenvault.plugin.dialog.ServerBankAdminHistoryDialog;
import dev.invisiblespiders.havenvault.plugin.dialog.VaultNavDialog;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankAnnouncements;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankHistoryEntry;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankHistorySettings;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankLedgerResult;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankRefundResult;
import dev.invisiblespiders.havenvault.plugin.service.ServerBankService;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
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
    private final ServerBankService serverBankService;
    private final HavenVaultArmoryService armoryService;
    private final MoneyFormatter moneyFormatter;
    private final Supplier<UpgradeRegistry> upgradeRegistry;
    private final Supplier<GuiSettings.VaultDialogSettings> vaultDialogSettings;
    private final Supplier<GuiSettings.ServerBankDialogSettings> serverBankDialogSettings;
    private final Supplier<ServerBankHistorySettings> serverBankHistorySettings;
    private final Function<String, Optional<UUID>> playerResolver;
    private final Messages messages;
    private final ClaimLimitService landClaimsLimitService; // nullable

    public VaultCommand(
        JavaPlugin plugin,
        BackupManager backupManager,
        HavenVaultStorageService storageService,
        HavenVaultBankService bankService,
        ServerBankService serverBankService,
        HavenVaultArmoryService armoryService,
        MoneyFormatter moneyFormatter,
        Supplier<UpgradeRegistry> upgradeRegistry,
        Supplier<GuiSettings.VaultDialogSettings> vaultDialogSettings,
        Function<String, Optional<UUID>> playerResolver,
        Messages messages,
        ClaimLimitService landClaimsLimitService
    ) {
        this(
            plugin,
            backupManager,
            storageService,
            bankService,
            serverBankService,
            armoryService,
            moneyFormatter,
            upgradeRegistry,
            vaultDialogSettings,
            null,
            ServerBankHistorySettings::defaults,
            playerResolver,
            messages,
            landClaimsLimitService
        );
    }

    public VaultCommand(
        JavaPlugin plugin,
        BackupManager backupManager,
        HavenVaultStorageService storageService,
        HavenVaultBankService bankService,
        ServerBankService serverBankService,
        HavenVaultArmoryService armoryService,
        MoneyFormatter moneyFormatter,
        Supplier<UpgradeRegistry> upgradeRegistry,
        Supplier<GuiSettings.VaultDialogSettings> vaultDialogSettings,
        Function<String, Optional<UUID>> playerResolver,
        Messages messages
    ) {
        this(
            plugin,
            backupManager,
            storageService,
            bankService,
            serverBankService,
            armoryService,
            moneyFormatter,
            upgradeRegistry,
            vaultDialogSettings,
            null,
            ServerBankHistorySettings::defaults,
            playerResolver,
            messages,
            null
        );
    }

    public VaultCommand(
        JavaPlugin plugin,
        BackupManager backupManager,
        HavenVaultStorageService storageService,
        HavenVaultBankService bankService,
        ServerBankService serverBankService,
        HavenVaultArmoryService armoryService,
        MoneyFormatter moneyFormatter,
        Supplier<UpgradeRegistry> upgradeRegistry,
        Supplier<GuiSettings.VaultDialogSettings> vaultDialogSettings,
        Supplier<GuiSettings.ServerBankDialogSettings> serverBankDialogSettings,
        Supplier<ServerBankHistorySettings> serverBankHistorySettings,
        Function<String, Optional<UUID>> playerResolver,
        Messages messages,
        ClaimLimitService landClaimsLimitService
    ) {
        this.plugin = plugin;
        this.backupManager = backupManager;
        this.storageService = storageService;
        this.bankService = bankService;
        this.serverBankService = serverBankService;
        this.armoryService = armoryService;
        this.moneyFormatter = moneyFormatter;
        this.upgradeRegistry = upgradeRegistry;
        this.vaultDialogSettings = vaultDialogSettings;
        this.serverBankDialogSettings = serverBankDialogSettings;
        this.serverBankHistorySettings = serverBankHistorySettings;
        this.playerResolver = playerResolver;
        this.messages = messages;
        this.landClaimsLimitService = landClaimsLimitService;
    }

    public VaultCommand(
        JavaPlugin plugin,
        BackupManager backupManager,
        HavenVaultStorageService storageService,
        HavenVaultBankService bankService,
        HavenVaultArmoryService armoryService,
        Supplier<UpgradeRegistry> upgradeRegistry,
        Supplier<GuiSettings.VaultDialogSettings> vaultDialogSettings,
        Function<String, Optional<UUID>> playerResolver,
        Messages messages
    ) {
        this(
            plugin,
            backupManager,
            storageService,
            bankService,
            null,
            armoryService,
            null,
            upgradeRegistry,
            vaultDialogSettings,
            null,
            ServerBankHistorySettings::defaults,
            playerResolver,
            messages,
            null
        );
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length >= 1 && args[0].equalsIgnoreCase("admin")) {
            return handleAdmin(sender, args);
        }
        if (sender instanceof org.bukkit.entity.Player player) {
            VaultNavDialog.show(player, vaultDialogSettings.get());
            return true;
        }
        messages.send(sender, "admin.usage", "Usage: /hvault admin <storage|bank|serverbank|armory|backup> ...");
        return true;
    }

    private boolean handleAdmin(CommandSender sender, String[] args) {
        if (args.length < 2) {
            messages.send(sender, "admin.usage", "Usage: /hvault admin <storage|bank|serverbank|armory|backup|claim> ...");
            return true;
        }
        switch (args[1].toLowerCase()) {
            case "storage" -> handleAdminStorage(sender, args);
            case "bank"    -> handleAdminBank(sender, args);
            case "serverbank" -> handleAdminServerBank(sender, args);
            case "armory"  -> handleAdminArmory(sender, args);
            case "backup"  -> handleAdminBackup(sender, args);
            case "claim"   -> handleAdminClaim(sender, args);
            default        -> messages.send(sender, "admin.usage", "Usage: /hvault admin <storage|bank|serverbank|armory|backup|claim> ...");
        }
        return true;
    }

    private void handleAdminStorage(CommandSender sender, String[] args) {
        if (!sender.hasPermission("havenvault.admin.storage")) {
            messages.send(sender, "admin.storage.no-permission", "You do not have permission to administer storage.");
            return;
        }
        if (args.length < 3) {
            messages.send(sender, "admin.storage.usage", "Usage: /vault admin storage <slots|slotcap> ...");
            return;
        }
        switch (args[2].toLowerCase()) {
            case "slots"   -> handleAdminStorageSlots(sender, args);
            case "slotcap" -> handleAdminStorageSlotcap(sender, args);
            default        -> messages.send(sender, "admin.storage.usage", "Usage: /vault admin storage <slots|slotcap> ...");
        }
    }

    private void handleAdminStorageSlots(CommandSender sender, String[] args) {
        if (args.length < 6) {
            messages.send(sender, "admin.storage.slots-usage", "Usage: /vault admin storage slots <set|add|remove> <player> <amount>");
            return;
        }
        String subcommand = args[3].toLowerCase();
        String playerName = args[4];
        int amount;
        try {
            amount = Integer.parseInt(args[5]);
        } catch (NumberFormatException e) {
            messages.send(sender, "admin.amount-positive-integer", "Amount must be a positive integer.");
            return;
        }
        if (amount < 0) {
            messages.send(sender, "admin.amount-non-negative", "Amount must be non-negative.");
            return;
        }
        Optional<UUID> playerId = playerResolver.apply(playerName);
        if (playerId.isEmpty()) {
            messages.send(sender, "admin.player-not-found", "Player not found: {player}", Map.of("player", playerName));
            return;
        }
        switch (subcommand) {
            case "set" -> {
                VaultResult<Void> result = storageService.setSlotCount(playerId.get(), amount);
                if (result.succeeded()) {
                    messages.send(sender, "admin.storage.slots-set", "Set {player} storage slots to {amount}.",
                        Map.of("player", playerName, "amount", String.valueOf(amount)));
                } else {
                    sendFailed(sender, result);
                }
            }
            case "add" -> {
                if (amount == 0) { messages.send(sender, "admin.amount-greater-than-zero", "Amount must be greater than 0."); return; }
                VaultResult<Void> result = storageService.addSlots(playerId.get(), amount);
                if (result.succeeded()) {
                    messages.send(sender, "admin.storage.slots-added", "Added {amount} storage slot(s) to {player}.",
                        Map.of("player", playerName, "amount", String.valueOf(amount)));
                } else {
                    sendFailed(sender, result);
                }
            }
            case "remove" -> {
                if (amount == 0) { messages.send(sender, "admin.amount-greater-than-zero", "Amount must be greater than 0."); return; }
                boolean force = args.length > 6 && args[6].equalsIgnoreCase("--force");
                VaultResult<Void> result = storageService.removeSlots(playerId.get(), amount, force);
                if (result.succeeded()) {
                    messages.send(sender, "admin.storage.slots-removed", "Removed {amount} storage slot(s) from {player}.",
                        Map.of("player", playerName, "amount", String.valueOf(amount)));
                } else if (result.failure().isPresent()
                        && result.failure().get().name().equals("SLOT_OCCUPIED")) {
                    messages.send(sender, "admin.storage.slots-occupied",
                        "{player} has occupied slots in the range. Use --force to delete.",
                        Map.of("player", playerName));
                } else {
                    sendFailed(sender, result);
                }
            }
            default -> messages.send(sender, "admin.storage.slots-usage", "Usage: /vault admin storage slots <set|add|remove> <player> <amount>");
        }
    }

    private void handleAdminStorageSlotcap(CommandSender sender, String[] args) {
        if (args.length < 7 || !args[3].equalsIgnoreCase("set")) {
            messages.send(sender, "admin.storage.slotcap-usage", "Usage: /vault admin storage slotcap set <player> <slot> <amount|unlimited>");
            return;
        }
        String playerName = args[4];
        int slotIndex;
        try {
            slotIndex = Integer.parseInt(args[5]);
        } catch (NumberFormatException e) {
            messages.send(sender, "admin.slot-non-negative-integer", "Slot index must be a non-negative integer.");
            return;
        }
        if (slotIndex < 0) {
            messages.send(sender, "admin.slot-non-negative", "Slot index must be non-negative.");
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
                messages.send(sender, "admin.capacity-positive-or-unlimited", "Capacity must be a positive number or unlimited.");
                return;
            }
            if (limit <= 0) {
                messages.send(sender, "admin.capacity-positive-or-unlimited", "Capacity must be a positive number or unlimited.");
                return;
            }
            capacity = Capacity.limited(limit);
        }
        Optional<UUID> playerId = playerResolver.apply(playerName);
        if (playerId.isEmpty()) {
            messages.send(sender, "admin.player-not-found", "Player not found: {player}", Map.of("player", playerName));
            return;
        }
        VaultResult<Void> result = storageService.setSlotCapacity(playerId.get(), slotIndex, capacity);
        if (result.succeeded()) {
            String capDisplay = capacity.isUnlimited() ? "unlimited"
                : String.valueOf(capacity.limit().getAsLong());
            messages.send(sender, "admin.storage.slotcap-set",
                "Set {player} slot {slot} capacity to {capacity}.",
                Map.of("player", playerName, "slot", String.valueOf(slotIndex), "capacity", capDisplay));
        } else {
            sendFailed(sender, result);
        }
    }

    private void handleAdminBank(CommandSender sender, String[] args) {
        if (!sender.hasPermission("havenvault.admin.bank")) {
            messages.send(sender, "admin.bank.no-permission", "You do not have permission to administer the bank.");
            return;
        }
        if (args.length < 3) {
            messages.send(sender, "admin.bank.usage", "Usage: /vault admin bank <cap|upgrade> ...");
            return;
        }
        switch (args[2].toLowerCase()) {
            case "cap"     -> handleAdminBankCap(sender, args);
            case "upgrade" -> handleAdminBankUpgrade(sender, args);
            default        -> messages.send(sender, "admin.bank.usage", "Usage: /vault admin bank <cap|upgrade> ...");
        }
    }

    private void handleAdminBankCap(CommandSender sender, String[] args) {
        if (args.length < 6 || !args[3].equalsIgnoreCase("set")) {
            messages.send(sender, "admin.bank.cap-usage", "Usage: /vault admin bank cap set <player> <amount>");
            return;
        }
        String playerName = args[4];
        BigDecimal cap;
        try {
            cap = new BigDecimal(args[5]);
        } catch (NumberFormatException e) {
            messages.send(sender, "admin.amount-valid-number", "Amount must be a valid number.");
            return;
        }
        if (cap.compareTo(BigDecimal.ZERO) < 0) {
            messages.send(sender, "admin.cap-non-negative", "Cap must be non-negative.");
            return;
        }
        Optional<UUID> playerId = playerResolver.apply(playerName);
        if (playerId.isEmpty()) {
            messages.send(sender, "admin.player-not-found", "Player not found: {player}", Map.of("player", playerName));
            return;
        }
        VaultResult<?> result = bankService.setBalanceCap(playerId.get(), cap);
        if (result.succeeded()) {
            messages.send(sender, "admin.bank.cap-set", "Set {player} bank cap to {cap}.",
                Map.of("player", playerName, "cap", cap.toPlainString()));
        } else {
            sendFailed(sender, result);
        }
    }

    private void handleAdminBankUpgrade(CommandSender sender, String[] args) {
        if (args.length < 5) {
            messages.send(sender, "admin.bank.upgrade-usage", "Usage: /vault admin bank upgrade <player> <upgrade-id>");
            return;
        }
        String playerName = args[3];
        String upgradeId = args[4];
        UpgradeDefinition def = upgradeRegistry.get().find(upgradeId);
        if (def == null) {
            messages.send(sender, "admin.bank.unknown-upgrade", "Unknown upgrade: {upgrade}",
                Map.of("upgrade", upgradeId));
            return;
        }
        Optional<UUID> playerId = playerResolver.apply(playerName);
        if (playerId.isEmpty()) {
            messages.send(sender, "admin.player-not-found", "Player not found: {player}", Map.of("player", playerName));
            return;
        }
        if (bankService.purchasedUpgrades(playerId.get()).contains(upgradeId)) {
            messages.send(sender, "admin.bank.upgrade-already-owned", "{player} already owns {upgrade}.",
                Map.of("player", playerName, "upgrade", upgradeId));
            return;
        }
        UpgradeContext context = new UpgradeContext(bankService, storageService, armoryService);
        for (UpgradeEffect effect : def.effects()) {
            VaultResult<Void> result = effect.validate(playerId.get(), context);
            if (!result.succeeded()) {
                messages.send(sender, "admin.bank.upgrade-record-failed", "Failed to record upgrade: {reason}",
                    Map.of("reason", failureText(result)));
                return;
            }
        }
        List<UpgradeEffect> appliedEffects = new java.util.ArrayList<>();
        for (UpgradeEffect effect : def.effects()) {
            VaultResult<Void> result = effect.apply(playerId.get(), context);
            if (!result.succeeded()) {
                rollbackEffects(appliedEffects, playerId.get(), context);
                messages.send(sender, "admin.bank.upgrade-record-failed", "Failed to record upgrade: {reason}",
                    Map.of("reason", failureText(result)));
                return;
            }
            appliedEffects.add(effect);
        }
        VaultResult<?> record = bankService.recordUpgrade(playerId.get(), upgradeId);
        if (record.succeeded()) {
            messages.send(sender, "admin.bank.upgrade-granted", "Granted upgrade {upgrade} to {player}.",
                Map.of("upgrade", upgradeId, "player", playerName));
        } else {
            rollbackEffects(appliedEffects, playerId.get(), context);
            messages.send(sender, "admin.bank.upgrade-record-failed", "Failed to record upgrade: {reason}",
                Map.of("reason", failureText(record)));
        }
    }

    private void handleAdminServerBank(CommandSender sender, String[] args) {
        if (!sender.hasPermission("havenvault.admin.serverbank")) {
            messages.send(sender, "admin.server-bank.no-permission",
                "You do not have permission to administer the Server Bank.");
            return;
        }
        if (serverBankService == null) {
            messages.send(sender, "admin.failed", "Failed: {reason}",
                Map.of("reason", "Server Bank service is unavailable."));
            return;
        }
        if (args.length < 3) {
            messages.send(sender, "admin.server-bank.usage",
                "Usage: /vault admin serverbank <balance|add|remove|refund|deposits|transactions> ...");
            return;
        }
        switch (args[2].toLowerCase()) {
            case "balance" -> handleAdminServerBankBalance(sender);
            case "add" -> handleAdminServerBankAdjustment(sender, args, false);
            case "remove" -> handleAdminServerBankAdjustment(sender, args, true);
            case "refund" -> handleAdminServerBankRefund(sender, args);
            case "deposits" -> handleAdminServerBankHistory(sender, true);
            case "transactions" -> handleAdminServerBankHistory(sender, false);
            default -> messages.send(sender, "admin.server-bank.usage",
                "Usage: /vault admin serverbank <balance|add|remove|refund|deposits|transactions> ...");
        }
    }

    private void handleAdminServerBankBalance(CommandSender sender) {
        VaultResult<ServerBankBalanceRecord> result = serverBankService.balance();
        if (result.succeeded()) {
            result.value().ifPresent(balance -> messages.send(
                sender,
                "admin.server-bank.balance",
                "Server Bank Balance: {balance}",
                Map.of("balance", balance.balance().toPlainString())
            ));
        } else {
            sendFailed(sender, result);
        }
    }

    private void handleAdminServerBankRefund(CommandSender sender, String[] args) {
        if (args.length < 5) {
            messages.send(
                sender,
                "admin.server-bank.refund-usage",
                "Usage: /vault admin serverbank refund <transaction-id> <reason>"
            );
            return;
        }
        long transactionId;
        try {
            transactionId = Long.parseLong(args[3]);
        } catch (NumberFormatException e) {
            messages.send(
                sender,
                "admin.server-bank.refund-usage",
                "Usage: /vault admin serverbank refund <transaction-id> <reason>"
            );
            return;
        }
        String reason = ServerBankCommand.joinReason(args, 4);
        if (reason.isBlank()) {
            messages.send(
                sender,
                "admin.server-bank.refund-usage",
                "Usage: /vault admin serverbank refund <transaction-id> <reason>"
            );
            return;
        }

        VaultResult<ServerBankRefundResult> result =
            serverBankService.refundDonation(transactionId, sender.getName(), reason);
        if (!result.succeeded()) {
            messages.send(
                sender,
                "admin.server-bank.refund-failed",
                "Server Bank refund failed: {reason}",
                Map.of("reason", failureText(result))
            );
            return;
        }

        ServerBankRefundResult refund = result.value().orElseThrow();
        Map<String, String> vars = new java.util.HashMap<>();
        vars.put("transaction_id", String.valueOf(refund.original().id()));
        vars.put("refund_transaction_id", String.valueOf(refund.refund().refundTransactionId()));
        vars.put("player", refund.original().playerName()
            .or(() -> refund.original().playerId().map(UUID::toString))
            .orElse("unknown"));
        putMoney(vars, "amount", refund.original().amount());
        putMoney(vars, "balance", refund.balance().balance());
        messages.send(
            sender,
            "admin.server-bank.refund-success",
            "Refunded transaction {transaction_id} for {player}: {amount}. Server Bank Balance: {balance}",
            vars
        );
    }

    private void handleAdminServerBankHistory(CommandSender sender, boolean depositsOnly) {
        ServerBankHistorySettings settings = serverBankHistorySettings != null
            ? serverBankHistorySettings.get()
            : ServerBankHistorySettings.defaults();
        if (shouldOpenServerBankHistoryDialog(sender, serverBankDialogSettings)) {
            org.bukkit.entity.Player player = (org.bukkit.entity.Player) sender;
            if (depositsOnly) {
                ServerBankAdminHistoryDialog.showDeposits(
                    player, serverBankService, moneyFormatter, serverBankDialogSettings.get(), settings, messages);
            } else {
                ServerBankAdminHistoryDialog.showTransactions(
                    player, serverBankService, moneyFormatter, serverBankDialogSettings.get(), settings, messages);
            }
            return;
        }
        VaultResult<List<ServerBankHistoryEntry>> result = depositsOnly
            ? serverBankService.recentAdminDeposits(settings.adminDepositsLimit())
            : serverBankService.recentAdminTransactions(settings.adminTransactionsLimit());
        if (!result.succeeded()) {
            messages.send(
                sender,
                "admin.server-bank.history-failed",
                "Server Bank history failed: {reason}",
                Map.of("reason", failureText(result))
            );
            return;
        }

        List<ServerBankHistoryEntry> rows = result.value().orElse(List.of());
        if (rows.isEmpty()) {
            messages.send(sender, "admin.server-bank.history-empty", "No Server Bank history entries found.");
            return;
        }
        for (ServerBankHistoryEntry row : rows) {
            messages.send(
                sender,
                depositsOnly ? "admin.server-bank.deposit-row" : "admin.server-bank.transaction-row",
                depositsOnly
                    ? "#{transaction_id} {player} donated {amount} via {source} at {created_at} ({refund_status})"
                    : "#{transaction_id} {type} {amount} {player} {actor} {reason} at {created_at}",
                historyVars(row)
            );
        }
    }

    static boolean shouldOpenServerBankHistoryDialog(
        CommandSender sender,
        Supplier<GuiSettings.ServerBankDialogSettings> serverBankDialogSettings
    ) {
        return sender instanceof org.bukkit.entity.Player && serverBankDialogSettings != null;
    }

    private void handleAdminServerBankAdjustment(CommandSender sender, String[] args, boolean remove) {
        if (args.length < 5) {
            messages.send(
                sender,
                remove ? "admin.server-bank.remove-usage" : "admin.server-bank.add-usage",
                remove
                    ? "Usage: /vault admin serverbank remove <amount> <reason>"
                    : "Usage: /vault admin serverbank add <amount> <reason>"
            );
            return;
        }
        Optional<BigDecimal> amount = ServerBankCommand.parsePositiveAmount(args[3]);
        if (amount.isEmpty()) {
            messages.send(sender, "admin.amount-greater-than-zero", "Amount must be greater than 0.");
            return;
        }
        BigDecimal adjustment = remove ? amount.get().negate() : amount.get();
        VaultResult<ServerBankLedgerResult> result = serverBankService.adjustDetailed(
            adjustment,
            sender.getName(),
            ServerBankCommand.joinReason(args, 4)
        );
        if (result.succeeded()) {
            result.value().ifPresent(ledger -> {
                messages.send(
                    sender,
                    "admin.server-bank.adjusted",
                    "Server Bank adjusted by {amount}. Balance: {balance}",
                    Map.of(
                        "amount", adjustment.toPlainString(),
                        "balance", ledger.balance().balance().toPlainString()
                    )
                );
                ServerBankAnnouncements.announce(
                    plugin.getServer(), messages, moneyFormatter, ledger.milestoneChange());
            });
        } else {
            sendFailed(sender, result);
        }
    }

    private void handleAdminArmory(CommandSender sender, String[] args) {
        if (!sender.hasPermission("havenvault.admin.armory")) {
            messages.send(sender, "admin.armory.no-permission", "You do not have permission to administer the armory.");
            return;
        }
        if (args.length < 3 || !args[2].equalsIgnoreCase("slots")) {
            messages.send(sender, "admin.armory.slots-usage", "Usage: /vault admin armory slots <set|add|remove> <player> <amount>");
            return;
        }
        handleAdminArmorySlots(sender, args);
    }

    private void handleAdminArmorySlots(CommandSender sender, String[] args) {
        if (args.length < 6) {
            messages.send(sender, "admin.armory.slots-usage", "Usage: /vault admin armory slots <set|add|remove> <player> <amount>");
            return;
        }
        String subcommand = args[3].toLowerCase();
        String playerName = args[4];
        int amount;
        try {
            amount = Integer.parseInt(args[5]);
        } catch (NumberFormatException e) {
            messages.send(sender, "admin.amount-positive-integer", "Amount must be a positive integer.");
            return;
        }
        if (amount < 0) {
            messages.send(sender, "admin.amount-non-negative", "Amount must be non-negative.");
            return;
        }
        Optional<UUID> playerId = playerResolver.apply(playerName);
        if (playerId.isEmpty()) {
            messages.send(sender, "admin.player-not-found", "Player not found: {player}", Map.of("player", playerName));
            return;
        }
        switch (subcommand) {
            case "set" -> {
                VaultResult<Void> result = armoryService.setSlotCount(playerId.get(), amount);
                if (result.succeeded()) {
                    messages.send(sender, "admin.armory.slots-set", "Set {player} armory slots to {amount}.",
                        Map.of("player", playerName, "amount", String.valueOf(amount)));
                } else {
                    sendFailed(sender, result);
                }
            }
            case "add" -> {
                if (amount == 0) { messages.send(sender, "admin.amount-greater-than-zero", "Amount must be greater than 0."); return; }
                VaultResult<Void> result = armoryService.addSlots(playerId.get(), amount);
                if (result.succeeded()) {
                    messages.send(sender, "admin.armory.slots-added", "Added {amount} armory slot(s) to {player}.",
                        Map.of("player", playerName, "amount", String.valueOf(amount)));
                } else {
                    sendFailed(sender, result);
                }
            }
            case "remove" -> {
                if (amount == 0) { messages.send(sender, "admin.amount-greater-than-zero", "Amount must be greater than 0."); return; }
                boolean force = args.length > 6 && args[6].equalsIgnoreCase("--force");
                VaultResult<Void> result = armoryService.removeSlots(playerId.get(), amount, force);
                if (result.succeeded()) {
                    messages.send(sender, "admin.armory.slots-removed", "Removed {amount} armory slot(s) from {player}.",
                        Map.of("player", playerName, "amount", String.valueOf(amount)));
                } else if (result.failure().isPresent()
                        && result.failure().get().name().equals("SLOT_OCCUPIED")) {
                    messages.send(sender, "admin.armory.slots-occupied",
                        "{player} has occupied slots in the range. Use --force to delete.",
                        Map.of("player", playerName));
                } else {
                    sendFailed(sender, result);
                }
            }
            default -> messages.send(sender, "admin.armory.slots-usage", "Usage: /vault admin armory slots <set|add|remove> <player> <amount>");
        }
    }

    private void handleAdminBackup(CommandSender sender, String[] args) {
        if (args.length < 3) {
            messages.send(sender, "admin.backup.usage", "Usage: /vault admin backup <create|list>");
            return;
        }
        switch (args[2].toLowerCase()) {
            case "create" -> runBackupCreate(sender);
            case "list"   -> runBackupList(sender);
            default       -> messages.send(sender, "admin.backup.usage", "Usage: /vault admin backup <create|list>");
        }
    }

    private void runBackupCreate(CommandSender sender) {
        if (!sender.hasPermission("havenvault.admin.backup")) {
            messages.send(sender, "admin.backup.create-no-permission", "You do not have permission to create backups.");
            return;
        }
        messages.send(sender, "admin.backup.running", "Running manual backup...");
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            List<BackupSystemResult> results = backupManager.runManualBackup();
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                for (BackupSystemResult result : results) {
                    sendBackupResult(sender, result);
                }
            });
        });
    }

    private void runBackupList(CommandSender sender) {
        if (!sender.hasPermission("havenvault.admin.backup")) {
            messages.send(sender, "admin.backup.list-no-permission", "You do not have permission to list backups.");
            return;
        }
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            Map<String, List<String>> backups;
            try {
                backups = backupManager.listBackups();
            } catch (IOException e) {
                plugin.getServer().getScheduler().runTask(plugin, () ->
                    messages.send(sender, "admin.backup.list-failed", "Failed to list backups: {reason}",
                        Map.of("reason", e.getMessage())));
                return;
            }
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                for (Map.Entry<String, List<String>> entry : backups.entrySet()) {
                    List<String> files = entry.getValue();
                    if (files.isEmpty()) {
                        messages.send(sender, "admin.backup.list-empty", "[{system}] No backups.",
                            Map.of("system", entry.getKey()));
                    } else {
                        messages.send(sender, "admin.backup.list-entry", "[{system}] {count} backup(s): {files}",
                            Map.of("system", entry.getKey(),
                                "count", String.valueOf(files.size()),
                                "files", String.join(", ", files)));
                    }
                }
            });
        });
    }

    private void sendBackupResult(CommandSender sender, BackupSystemResult result) {
        switch (result.status()) {
            case CREATED -> messages.send(sender, "admin.backup.result-created", "[{system}] Backup created.",
                Map.of("system", result.systemName()));
            case SKIPPED -> messages.send(sender, "admin.backup.result-skipped", "[{system}] Already backed up today.",
                Map.of("system", result.systemName()));
            case FAILED -> messages.send(sender, "admin.backup.result-failed", "[{system}] Backup failed: {reason}",
                Map.of("system", result.systemName(), "reason", result.errorMessage()));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) return filterPrefix(List.of("admin"), args[0]);
        if (!args[0].equalsIgnoreCase("admin")) return List.of();
        if (args.length == 2) return filterPrefix(List.of("storage", "bank", "serverbank", "armory", "backup", "claim"), args[1]);
        return switch (args[1].toLowerCase()) {
            case "backup"  -> completeBackup(args);
            case "storage" -> completeStorage(sender, args);
            case "bank"    -> completeBank(sender, args);
            case "serverbank" -> completeServerBank(sender, args);
            case "armory"  -> completeArmory(sender, args);
            case "claim"   -> completeClaim(sender, args);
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

    private List<String> completeServerBank(CommandSender sender, String[] args) {
        if (!sender.hasPermission("havenvault.admin.serverbank")) return List.of();
        if (args.length == 3) {
            return filterPrefix(List.of("balance", "add", "remove", "refund", "deposits", "transactions"), args[2]);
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

    private void handleAdminClaim(CommandSender sender, String[] args) {
        if (!sender.hasPermission("havenvault.admin.claim")) {
            messages.send(sender, "admin.claim.no-permission",
                "You do not have permission to administer claim limits.");
            return;
        }
        if (landClaimsLimitService == null) {
            messages.send(sender, "admin.claim.unavailable", "HavenClaims is not installed.");
            return;
        }
        if (args.length < 3 || !args[2].equalsIgnoreCase("limit")) {
            messages.send(sender, "admin.claim.usage",
                "Usage: /hvault admin claim limit <set|add|remove> <player|uuid> <amount>");
            return;
        }
        handleAdminClaimLimit(sender, args);
    }

    private void handleAdminClaimLimit(CommandSender sender, String[] args) {
        if (args.length < 6) {
            messages.send(sender, "admin.claim.usage",
                "Usage: /hvault admin claim limit <set|add|remove> <player|uuid> <amount>");
            return;
        }
        String subcommand = args[3].toLowerCase();
        String target = args[4];
        int amount;
        try {
            amount = Integer.parseInt(args[5]);
        } catch (NumberFormatException e) {
            messages.send(sender, "admin.amount-positive-integer", "Amount must be a positive integer.");
            return;
        }
        if (amount < 1) {
            messages.send(sender, "admin.claim.amount-at-least-one", "Amount must be at least 1.");
            return;
        }
        Optional<UUID> playerId = resolveId(target);
        if (playerId.isEmpty()) {
            messages.send(sender, "admin.player-not-found", "Player not found: {player}",
                Map.of("player", target));
            return;
        }
        switch (subcommand) {
            case "set" -> {
                landClaimsLimitService.setLimit(playerId.get(), amount);
                messages.send(sender, "admin.claim.limit-set",
                    "Set {player} claim chunk limit to {amount}.",
                    Map.of("player", target, "amount", String.valueOf(amount)));
            }
            case "add" -> {
                landClaimsLimitService.addChunks(playerId.get(), amount);
                int newLimit = landClaimsLimitService.getLimit(playerId.get());
                messages.send(sender, "admin.claim.limit-added",
                    "Added {amount} claim chunk(s) to {player}. New limit: {limit}.",
                    Map.of("player", target, "amount", String.valueOf(amount), "limit", String.valueOf(newLimit)));
            }
            case "remove" -> {
                landClaimsLimitService.removeChunks(playerId.get(), amount);
                int newLimit = landClaimsLimitService.getLimit(playerId.get());
                messages.send(sender, "admin.claim.limit-removed",
                    "Removed {amount} claim chunk(s) from {player}. New limit: {limit}.",
                    Map.of("player", target, "amount", String.valueOf(amount), "limit", String.valueOf(newLimit)));
            }
            default -> messages.send(sender, "admin.claim.usage",
                "Usage: /hvault admin claim limit <set|add|remove> <player|uuid> <amount>");
        }
    }

    private Optional<UUID> resolveId(String arg) {
        try {
            return Optional.of(UUID.fromString(arg));
        } catch (IllegalArgumentException e) {
            return playerResolver.apply(arg);
        }
    }

    private List<String> completeClaim(CommandSender sender, String[] args) {
        if (!sender.hasPermission("havenvault.admin.claim")) return List.of();
        if (args.length == 3) return filterPrefix(List.of("limit"), args[2]);
        if (args.length == 4 && args[2].equalsIgnoreCase("limit")) {
            return filterPrefix(List.of("set", "add", "remove"), args[3]);
        }
        if (args.length == 5 && args[2].equalsIgnoreCase("limit")) return onlinePlayerNames(args[4]);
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

    private void putMoney(Map<String, String> vars, String key, BigDecimal amount) {
        if (moneyFormatter != null) {
            moneyFormatter.putVars(vars, key, amount);
            return;
        }
        vars.put(key, amount.toPlainString());
        vars.put(key + "_raw", amount.toPlainString());
    }

    private Map<String, String> historyVars(ServerBankHistoryEntry row) {
        Map<String, String> vars = new java.util.HashMap<>();
        var transaction = row.transaction();
        vars.put("transaction_id", String.valueOf(transaction.id()));
        vars.put("type", transaction.type().name());
        vars.put("player", transaction.playerName()
            .or(() -> transaction.playerId().map(UUID::toString))
            .orElse(""));
        vars.put("actor", transaction.actorName().orElse(""));
        vars.put("reason", transaction.reason().orElse(""));
        vars.put("source", transaction.reason().orElse(""));
        vars.put("created_at", transaction.createdAt().toString());
        vars.put("refund_status", row.refunded() ? "refunded" : "refundable");
        row.refund().ifPresent(refund -> {
            vars.put("refund_transaction_id", String.valueOf(refund.refundTransactionId()));
            vars.put("refund_actor", refund.actorName());
            vars.put("refund_reason", refund.reason());
            vars.put("refund_created_at", refund.createdAt().toString());
        });
        putMoney(vars, "amount", transaction.amount());
        putMoney(vars, "balance", transaction.balanceAfter());
        putMoney(vars, "balance_after", transaction.balanceAfter());
        return vars;
    }

    private void sendFailed(CommandSender sender, VaultResult<?> result) {
        messages.send(sender, "admin.failed", "Failed: {reason}", Map.of("reason", failureText(result)));
    }

    private static void rollbackEffects(
        List<UpgradeEffect> effects,
        UUID playerId,
        UpgradeContext context
    ) {
        for (int i = effects.size() - 1; i >= 0; i--) {
            effects.get(i).rollback(playerId, context);
        }
    }
}
