package dev.invisiblespiders.havenvault.plugin.dialog;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

public final class BankWithdrawDialog {

    private static final String AMOUNT_KEY = "amount";

    private BankWithdrawDialog() {}

    public static void show(
        Player player,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        UpgradeRegistry upgradeRegistry
    ) {
        if (economy == null) {
            player.sendMessage(Component.text("Economy is unavailable.", NamedTextColor.RED));
            return;
        }

        BankAccountView account = bankService.account(player.getUniqueId());
        BigDecimal bankBal = account.balance();
        BigDecimal cap = account.balanceCap();
        String walletStr = economy.format(economy.getBalance(player.getUniqueId()));

        ClickCallback.Options opts = BankDialog.oneTimeOpts();
        ClickCallback.Options unlimitedOpts = ClickCallback.Options.builder()
            .uses(ClickCallback.UNLIMITED_USES)
            .lifetime(Duration.ofMinutes(10))
            .build();

        ActionButton btn10  = presetBtn("10%",  pct(bankBal, 10),  bankService, storageService, economy, upgradeRegistry, opts);
        ActionButton btn25  = presetBtn("25%",  pct(bankBal, 25),  bankService, storageService, economy, upgradeRegistry, opts);
        ActionButton btn50  = presetBtn("50%",  pct(bankBal, 50),  bankService, storageService, economy, upgradeRegistry, opts);
        ActionButton btnAll = presetBtn("All",  bankBal,           bankService, storageService, economy, upgradeRegistry, opts);

        ActionButton confirmBtn = ActionButton.builder(Component.text("Confirm ↵").color(NamedTextColor.GOLD))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                String raw = view.getText(AMOUNT_KEY);
                BigDecimal amount = BankDepositDialog.parseAmount(p, raw);
                if (amount == null) {
                    BankWithdrawDialog.show(p, bankService, storageService, economy, upgradeRegistry);
                    return;
                }
                doWithdraw(p, amount, bankService, storageService, economy, upgradeRegistry);
            }, unlimitedOpts))
            .build();

        ActionButton backBtn = ActionButton.builder(Component.text("← Back"))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                BankDialog.show(p, bankService, storageService, economy, upgradeRegistry);
            }, opts))
            .build();

        Dialog dialog = Dialog.create(factory ->
            factory.empty()
                .base(DialogBase.builder(Component.text("Withdraw"))
                    .body(List.of(
                        DialogBody.plainMessage(Component.text(
                            "Bank: " + bankBal.toPlainString() + " / " + cap.toPlainString())),
                        DialogBody.plainMessage(Component.text("Wallet: " + walletStr))
                    ))
                    .inputs(List.of(
                        DialogInput.text(AMOUNT_KEY, Component.text("Custom Amount"))
                            .maxLength(20)
                            .build()
                    ))
                    .afterAction(DialogBase.DialogAfterAction.CLOSE)
                    .build())
                .type(DialogType.multiAction(
                    List.of(btn10, btn25, btn50, btnAll, confirmBtn), backBtn, 2))
        );

        player.showDialog(dialog);
    }

    private static ActionButton presetBtn(
        String label, BigDecimal amount,
        HavenVaultBankService bankService, HavenVaultStorageService storageService,
        HavenEconomyService economy, UpgradeRegistry upgradeRegistry,
        ClickCallback.Options opts
    ) {
        return ActionButton.builder(Component.text(label).color(NamedTextColor.GOLD))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                    p.sendMessage(Component.text("Nothing to withdraw.", NamedTextColor.RED));
                    BankDialog.show(p, bankService, storageService, economy, upgradeRegistry);
                    return;
                }
                doWithdraw(p, amount, bankService, storageService, economy, upgradeRegistry);
            }, opts))
            .build();
    }

    private static void doWithdraw(
        Player player, BigDecimal amount,
        HavenVaultBankService bankService, HavenVaultStorageService storageService,
        HavenEconomyService economy, UpgradeRegistry upgradeRegistry
    ) {
        VaultResult<BankAccountView> result = bankService.withdraw(player.getUniqueId(), amount);
        if (result.succeeded()) {
            result.value().ifPresent(acc ->
                player.sendMessage(Component.text(
                    "Withdrew " + amount.toPlainString()
                    + ". Bank: " + acc.balance().toPlainString(),
                    NamedTextColor.GREEN)));
        } else {
            player.sendMessage(Component.text("Withdrawal failed: " + result.message(), NamedTextColor.RED));
        }
        BankDialog.show(player, bankService, storageService, economy, upgradeRegistry);
    }

    private static BigDecimal pct(BigDecimal base, int percent) {
        return base.multiply(BigDecimal.valueOf(percent))
            .divide(BigDecimal.valueOf(100), 2, RoundingMode.FLOOR);
    }
}
