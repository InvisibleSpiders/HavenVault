package dev.invisiblespiders.havenvault.plugin.dialog;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.MoneyFormatter;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

public final class BankDialog {

    private BankDialog() {}

    public static void show(
        Player player,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        MoneyFormatter moneyFormatter,
        UpgradeRegistry upgradeRegistry,
        GuiSettings.BankDialogSettings settings,
        Messages messages
    ) {
        BankAccountView account = bankService.account(player.getUniqueId());

        BigDecimal wallet = economy != null
            ? BigDecimal.valueOf(economy.getBalance(player.getUniqueId()))
            : BigDecimal.ZERO;
        String walletStr = economy != null
            ? moneyFormatter.format(wallet)
            : "unavailable";
        String rateStr = account.currentInterestRate()
            .multiply(BigDecimal.valueOf(100))
            .stripTrailingZeros().toPlainString();
        String streakStr = String.valueOf(account.streakDays());
        Map<String, String> walletVars = new HashMap<>();
        walletVars.put("wallet", walletStr);
        walletVars.put("wallet_raw", economy != null ? moneyFormatter.raw(wallet) : "unavailable");
        Map<String, String> balanceVars = new HashMap<>();
        moneyFormatter.putVars(balanceVars, "balance", account.balance());
        moneyFormatter.putVars(balanceVars, "cap", account.balanceCap());

        ClickCallback.Options opts = oneTimeOpts();

        ActionButton depositBtn = ActionButton.builder(
                settings.component(player, settings.depositLabel, Map.of()).color(NamedTextColor.GREEN))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                BankDepositDialog.show(p, bankService, storageService, economy, moneyFormatter,
                    upgradeRegistry, settings, messages);
            }, opts))
            .build();

        ActionButton withdrawBtn = ActionButton.builder(
                settings.component(player, settings.withdrawLabel, Map.of()).color(NamedTextColor.GOLD))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                BankWithdrawDialog.show(p, bankService, storageService, economy, moneyFormatter,
                    upgradeRegistry, settings, messages);
            }, opts))
            .build();

        ActionButton upgradesBtn = ActionButton.builder(
                settings.component(player, settings.upgradesLabel, Map.of()).color(NamedTextColor.AQUA))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                UpgradesDialog.show(p, bankService, storageService, economy, moneyFormatter,
                    upgradeRegistry, settings, messages);
            }, opts))
            .build();

        ActionButton closeBtn = ActionButton.builder(settings.component(player, settings.closeLabel, Map.of()))
            .action(DialogAction.customClick((view, audience) -> {
                if (audience instanceof Player p) p.closeDialog();
            }, opts))
            .build();

        Dialog dialog = Dialog.create(factory ->
            factory.empty()
                .base(DialogBase.builder(settings.component(player, settings.title, Map.of()))
                    .body(List.of(
                        DialogBody.plainMessage(settings.component(player, settings.walletLine,
                            walletVars)),
                        DialogBody.plainMessage(settings.component(player, settings.balanceLine,
                            balanceVars)),
                        DialogBody.plainMessage(settings.component(player, settings.interestLine,
                            Map.of("rate", rateStr, "streak", streakStr)))
                    ))
                    .afterAction(DialogBase.DialogAfterAction.CLOSE)
                    .build())
                .type(DialogType.multiAction(
                    List.of(depositBtn, withdrawBtn, upgradesBtn), closeBtn, 2))
        );

        player.showDialog(dialog);
    }

    static ClickCallback.Options oneTimeOpts() {
        return ClickCallback.Options.builder()
            .uses(1)
            .lifetime(Duration.ofMinutes(10))
            .build();
    }
}
