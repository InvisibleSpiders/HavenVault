package dev.invisiblespiders.havenvault.plugin.dialog;

import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.bank.MoneyFormatter;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionType;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankHistoryEntry;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankHistorySettings;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankRefundResult;
import dev.invisiblespiders.havenvault.plugin.service.ServerBankService;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

public final class ServerBankAdminHistoryDialog {

    private ServerBankAdminHistoryDialog() {}

    public static void showDeposits(
        Player player,
        ServerBankService serverBankService,
        MoneyFormatter moneyFormatter,
        GuiSettings.ServerBankDialogSettings settings,
        ServerBankHistorySettings historySettings,
        Messages messages
    ) {
        VaultResult<List<ServerBankHistoryEntry>> result =
            serverBankService.recentAdminDeposits(historySettings.adminDepositsLimit());
        showHistory(player, serverBankService, moneyFormatter, settings, historySettings, messages, result, true);
    }

    public static void showTransactions(
        Player player,
        ServerBankService serverBankService,
        MoneyFormatter moneyFormatter,
        GuiSettings.ServerBankDialogSettings settings,
        ServerBankHistorySettings historySettings,
        Messages messages
    ) {
        VaultResult<List<ServerBankHistoryEntry>> result =
            serverBankService.recentAdminTransactions(historySettings.adminTransactionsLimit());
        showHistory(player, serverBankService, moneyFormatter, settings, historySettings, messages, result, false);
    }

    static boolean refundable(ServerBankHistoryEntry entry) {
        if (entry.refunded()) return false;
        if (entry.transaction().type() != ServerBankTransactionType.PLAYER_DONATION) return false;
        if (entry.transaction().playerId().isEmpty()) return false;
        String reason = entry.transaction().reason().orElse("");
        return reason.equals("donation") || reason.equals("bank-transfer");
    }

    static Map<String, String> historyVars(MoneyFormatter moneyFormatter, ServerBankHistoryEntry row) {
        Map<String, String> vars = new HashMap<>();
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
        putMoney(moneyFormatter, vars, "amount", transaction.amount());
        putMoney(moneyFormatter, vars, "balance", transaction.balanceAfter());
        putMoney(moneyFormatter, vars, "balance_after", transaction.balanceAfter());
        return vars;
    }

    private static void showHistory(
        Player player,
        ServerBankService serverBankService,
        MoneyFormatter moneyFormatter,
        GuiSettings.ServerBankDialogSettings settings,
        ServerBankHistorySettings historySettings,
        Messages messages,
        VaultResult<List<ServerBankHistoryEntry>> result,
        boolean depositsOnly
    ) {
        if (!result.succeeded()) {
            messages.sendComponent(player, "admin.server-bank.history-failed",
                "Server-bank history failed: {reason}", Map.of("reason", result.message()));
            return;
        }

        List<ServerBankHistoryEntry> rows = result.value().orElse(List.of());
        List<DialogBody> body = rows.isEmpty()
            ? List.of(DialogBody.plainMessage(settings.component(player, settings.historyEmpty, Map.of())))
            : List.of();
        List<ActionButton> buttons = rows.stream()
            .map(row -> historyButton(
                player,
                serverBankService,
                moneyFormatter,
                settings,
                historySettings,
                messages,
                row,
                depositsOnly
            ))
            .toList();
        ActionButton closeButton = closeButton(player, settings);
        Dialog dialog = Dialog.create(factory ->
            factory.empty()
                .base(DialogBase.builder(settings.component(
                        player,
                        depositsOnly ? settings.adminDepositsTitle : settings.adminTransactionsTitle,
                        Map.of()
                    ))
                    .body(body)
                    .afterAction(DialogBase.DialogAfterAction.CLOSE)
                    .build())
                .type(DialogType.multiAction(buttons, closeButton, 1))
        );
        player.showDialog(dialog);
    }

    private static ActionButton historyButton(
        Player player,
        ServerBankService serverBankService,
        MoneyFormatter moneyFormatter,
        GuiSettings.ServerBankDialogSettings settings,
        ServerBankHistorySettings historySettings,
        Messages messages,
        ServerBankHistoryEntry row,
        boolean depositsOnly
    ) {
        Map<String, String> vars = historyVars(moneyFormatter, row);
        String format = depositsOnly ? settings.adminDepositRowFormat : settings.adminTransactionRowFormat;
        boolean canRefund = depositsOnly && historySettings.refundsEnabled() && refundable(row);
        ActionButton.Builder builder = ActionButton.builder(settings.component(player, format, vars)
            .color(canRefund ? NamedTextColor.YELLOW : NamedTextColor.GRAY));
        ClickCallback.Options opts = BankDialog.oneTimeOpts();
        if (canRefund) {
            builder.action(DialogAction.customClick((view, audience) -> {
                if (audience instanceof Player p) {
                    showRefundConfirm(p, serverBankService, moneyFormatter, settings, historySettings, messages, row);
                }
            }, opts));
        } else {
            builder.action(DialogAction.customClick((view, audience) -> {}, opts));
        }
        return builder.build();
    }

    private static void showRefundConfirm(
        Player player,
        ServerBankService serverBankService,
        MoneyFormatter moneyFormatter,
        GuiSettings.ServerBankDialogSettings settings,
        ServerBankHistorySettings historySettings,
        Messages messages,
        ServerBankHistoryEntry row
    ) {
        Map<String, String> vars = historyVars(moneyFormatter, row);
        List<DialogBody> body = settings.refundConfirmBody.stream()
            .<DialogBody>map(line -> DialogBody.plainMessage(settings.component(player, line, vars)))
            .toList();
        ClickCallback.Options opts = BankDialog.oneTimeOpts();
        ActionButton confirm = ActionButton.builder(settings.component(player, settings.refundConfirmButton, vars)
                .color(NamedTextColor.GREEN))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                VaultResult<ServerBankRefundResult> result = serverBankService.refundDonation(
                    row.transaction().id(), p.getName(), "Dialog refund"
                );
                sendRefundResult(p, messages, moneyFormatter, result);
                showDeposits(p, serverBankService, moneyFormatter, settings, historySettings, messages);
            }, opts))
            .build();
        ActionButton cancel = ActionButton.builder(settings.component(player, settings.refundCancelButton, vars))
            .action(DialogAction.customClick((view, audience) -> {
                if (audience instanceof Player p) {
                    showDeposits(p, serverBankService, moneyFormatter, settings, historySettings, messages);
                }
            }, opts))
            .build();
        Dialog dialog = Dialog.create(factory ->
            factory.empty()
                .base(DialogBase.builder(settings.component(player, settings.refundConfirmTitle, vars))
                    .body(body)
                    .afterAction(DialogBase.DialogAfterAction.CLOSE)
                    .build())
                .type(DialogType.confirmation(confirm, cancel))
        );
        player.showDialog(dialog);
    }

    private static ActionButton closeButton(Player player, GuiSettings.ServerBankDialogSettings settings) {
        return ActionButton.builder(settings.component(player, settings.backLabel, Map.of()))
            .action(DialogAction.customClick((view, audience) -> {
                if (audience instanceof Player p) p.closeDialog();
            }, BankDialog.oneTimeOpts()))
            .build();
    }

    private static void sendRefundResult(
        Player player,
        Messages messages,
        MoneyFormatter moneyFormatter,
        VaultResult<ServerBankRefundResult> result
    ) {
        if (!result.succeeded()) {
            messages.sendComponent(player, "admin.server-bank.refund-failed",
                "Server-bank refund failed: {reason}", Map.of("reason", result.message()));
            return;
        }
        ServerBankRefundResult refund = result.value().orElseThrow();
        Map<String, String> vars = new HashMap<>();
        vars.put("transaction_id", String.valueOf(refund.original().id()));
        vars.put("refund_transaction_id", String.valueOf(refund.refund().refundTransactionId()));
        vars.put("player", refund.original().playerName()
            .or(() -> refund.original().playerId().map(UUID::toString))
            .orElse("unknown"));
        putMoney(moneyFormatter, vars, "amount", refund.original().amount());
        putMoney(moneyFormatter, vars, "balance", refund.balance().balance());
        messages.sendComponent(player, "admin.server-bank.refund-success",
            "Refunded transaction {transaction_id} for {player}: {amount}. Server Bank Balance: {balance}", vars);
    }

    private static void putMoney(
        MoneyFormatter moneyFormatter,
        Map<String, String> vars,
        String key,
        BigDecimal amount
    ) {
        if (moneyFormatter != null) {
            moneyFormatter.putVars(vars, key, amount);
            return;
        }
        vars.put(key, amount.toPlainString());
        vars.put(key + "_raw", amount.toPlainString());
    }
}
