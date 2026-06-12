package dev.invisiblespiders.havenvault.plugin.command;

import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
import dev.invisiblespiders.havenvault.plugin.service.ServerBankService;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class ServerBankCommand implements CommandExecutor, TabCompleter {

    private final ServerBankService serverBankService;
    private final Messages messages;

    public ServerBankCommand(ServerBankService serverBankService, Messages messages) {
        this.serverBankService = Objects.requireNonNull(serverBankService, "serverBankService");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("balance")) {
            handleBalance(sender);
            return true;
        }
        if (args[0].equalsIgnoreCase("deposit")) {
            handleDeposit(sender, args);
            return true;
        }
        messages.send(sender, "server-bank.usage", "&cUsage: /serverbank [balance|deposit] [amount]");
        return true;
    }

    private void handleBalance(CommandSender sender) {
        VaultResult<ServerBankBalanceRecord> result = serverBankService.balance();
        if (result.succeeded()) {
            result.value().ifPresent(balance -> messages.send(
                sender,
                "server-bank.balance",
                "&6Server bank: &f{balance}",
                Map.of("balance", balance.balance().toPlainString())
            ));
        } else {
            messages.send(sender, "server-bank.failed", "&cServer bank failed: {reason}",
                Map.of("reason", result.message()));
        }
    }

    private void handleDeposit(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player.players-only", "&cThis command can only be used by players.");
            return;
        }
        if (args.length < 2) {
            messages.send(player, "server-bank.deposit-usage", "&cUsage: /serverbank deposit <amount>");
            return;
        }
        Optional<BigDecimal> amount = parsePositiveAmount(args[1]);
        if (amount.isEmpty()) {
            messages.send(player, "server-bank.invalid-amount", "&cInvalid server-bank amount: {amount}",
                Map.of("amount", args[1]));
            return;
        }
        VaultResult<ServerBankBalanceRecord> result = serverBankService.donate(
            player.getUniqueId(),
            player.getName(),
            amount.get()
        );
        if (result.succeeded()) {
            result.value().ifPresent(balance -> messages.send(
                player,
                "server-bank.deposit-success",
                "&aDonated &f{amount}&a to the server bank. Balance: &f{balance}",
                Map.of(
                    "amount", amount.get().toPlainString(),
                    "balance", balance.balance().toPlainString()
                )
            ));
        } else if (result.failure().filter(failure -> failure == VaultFailure.INSUFFICIENT_FUNDS).isPresent()) {
            messages.send(player, "server-bank.insufficient-wallet", "&cInsufficient wallet balance.");
        } else {
            messages.send(player, "server-bank.deposit-failed", "&cServer-bank deposit failed: {reason}",
                Map.of("reason", result.message()));
        }
    }

    static Optional<BigDecimal> parsePositiveAmount(String raw) {
        try {
            BigDecimal amount = new BigDecimal(raw).setScale(2, RoundingMode.HALF_UP);
            return amount.compareTo(BigDecimal.ZERO) > 0 ? Optional.of(amount) : Optional.empty();
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    static String joinReason(String[] args, int startIndex) {
        if (args.length <= startIndex) {
            return "";
        }
        return String.join(" ", Arrays.copyOfRange(args, startIndex, args.length));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            return List.of("balance", "deposit").stream()
                .filter(option -> option.startsWith(args[0].toLowerCase()))
                .toList();
        }
        return List.of();
    }
}
