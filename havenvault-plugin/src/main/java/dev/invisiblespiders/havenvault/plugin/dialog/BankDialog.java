package dev.invisiblespiders.havenvault.plugin.dialog;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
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
        UpgradeRegistry upgradeRegistry,
        GuiSettings.BankDialogSettings settings
    ) {
        BankAccountView account = bankService.account(player.getUniqueId());

        String walletStr = economy != null
            ? economy.format(economy.getBalance(player.getUniqueId()))
            : "unavailable";
        String balanceStr = economy != null
            ? economy.format(account.balance().doubleValue())
            : account.balance().toPlainString();
        String capStr = economy != null
            ? economy.format(account.balanceCap().doubleValue())
            : account.balanceCap().toPlainString();
        String rateStr = account.currentInterestRate()
            .multiply(BigDecimal.valueOf(100))
            .stripTrailingZeros().toPlainString();
        String streakStr = String.valueOf(account.streakDays());

        ClickCallback.Options opts = oneTimeOpts();

        ActionButton depositBtn = ActionButton.builder(
                Component.text(settings.depositLabel).color(NamedTextColor.GREEN))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                BankDepositDialog.show(p, bankService, storageService, economy, upgradeRegistry, settings);
            }, opts))
            .build();

        ActionButton withdrawBtn = ActionButton.builder(
                Component.text(settings.withdrawLabel).color(NamedTextColor.GOLD))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                BankWithdrawDialog.show(p, bankService, storageService, economy, upgradeRegistry, settings);
            }, opts))
            .build();

        ActionButton upgradesBtn = ActionButton.builder(
                Component.text(settings.upgradesLabel).color(NamedTextColor.AQUA))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                UpgradesDialog.show(p, bankService, storageService, economy, upgradeRegistry, settings);
            }, opts))
            .build();

        ActionButton closeBtn = ActionButton.builder(Component.text(settings.closeLabel))
            .action(DialogAction.customClick((view, audience) -> {
                if (audience instanceof Player p) p.closeDialog();
            }, opts))
            .build();

        Dialog dialog = Dialog.create(factory ->
            factory.empty()
                .base(DialogBase.builder(Component.text(settings.title))
                    .body(List.of(
                        DialogBody.plainMessage(Component.text(settings.formatWallet(walletStr))),
                        DialogBody.plainMessage(Component.text(settings.formatBalance(balanceStr, capStr))),
                        DialogBody.plainMessage(Component.text(settings.formatInterest(rateStr, streakStr)))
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
