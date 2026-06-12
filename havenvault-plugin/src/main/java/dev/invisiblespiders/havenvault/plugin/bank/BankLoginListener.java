package dev.invisiblespiders.havenvault.plugin.bank;

import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Objects;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

public final class BankLoginListener implements Listener {

    private final HavenVaultBankService bankService;
    private final MoneyFormatter moneyFormatter;
    private final Messages messages;

    public BankLoginListener(HavenVaultBankService bankService, MoneyFormatter moneyFormatter, Messages messages) {
        this.bankService = Objects.requireNonNull(bankService, "bankService");
        this.moneyFormatter = Objects.requireNonNull(moneyFormatter, "moneyFormatter");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        BigDecimal balanceBefore = bankService.account(player.getUniqueId()).balance();
        VaultResult<BankAccountView> result = bankService.accrueForLogin(player.getUniqueId());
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
            "&aWelcome back. Your bank accrued &f{amount}&a while you were away.",
            moneyFormatter.vars("amount", amount));
    }
}
