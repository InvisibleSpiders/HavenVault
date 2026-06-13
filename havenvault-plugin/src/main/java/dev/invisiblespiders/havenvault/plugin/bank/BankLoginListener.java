package dev.invisiblespiders.havenvault.plugin.bank;

import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.service.BankServiceImpl;
import dev.invisiblespiders.havenvault.plugin.service.ServerBankService;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import java.math.BigDecimal;
import java.util.Objects;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

public final class BankLoginListener implements Listener {

    public static final String INTEREST_EXEMPT_PERMISSION = "havenvault.serverbank.exempt.interest";

    private final BankServiceImpl bankService;
    private final ServerBankService serverBankService;
    private final MoneyFormatter moneyFormatter;
    private final Messages messages;

    public BankLoginListener(
        BankServiceImpl bankService,
        ServerBankService serverBankService,
        MoneyFormatter moneyFormatter,
        Messages messages
    ) {
        this.bankService = Objects.requireNonNull(bankService, "bankService");
        this.serverBankService = Objects.requireNonNull(serverBankService, "serverBankService");
        this.moneyFormatter = Objects.requireNonNull(moneyFormatter, "moneyFormatter");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        BigDecimal balanceBefore = bankService.account(player.getUniqueId()).balance();
        BigDecimal serverBankBonus = player.hasPermission(INTEREST_EXEMPT_PERMISSION)
            ? BigDecimal.ZERO
            : serverBankService.milestoneSnapshot().bonusInterestRate();
        VaultResult<BankAccountView> result =
            bankService.accrueForLogin(player.getUniqueId(), serverBankBonus);
        if (!result.succeeded()) return;
        result.value().ifPresent(updated -> {
            BigDecimal earned = updated.balance().subtract(balanceBefore);
            if (earned.compareTo(BigDecimal.ZERO) > 0) {
                sendInterestMessage(player, earned);
            }
        });
    }

    private void sendInterestMessage(Player player, BigDecimal amount) {
        messages.send(player, "bank.login-collection",
            "&aWelcome back. Your Bank accrued &f{amount}&a while you were away.",
            moneyFormatter.vars("amount", amount));
    }
}
