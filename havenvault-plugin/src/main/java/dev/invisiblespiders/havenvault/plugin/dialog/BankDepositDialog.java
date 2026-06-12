package dev.invisiblespiders.havenvault.plugin.dialog;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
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

public final class BankDepositDialog {

    private static final String AMOUNT_KEY = "amount";

    private BankDepositDialog() {}

    public static void show(
        Player player,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        UpgradeRegistry upgradeRegistry,
        GuiSettings.BankDialogSettings settings
    ) {
        if (economy == null) {
            player.sendMessage(Component.text("Economy is unavailable.", NamedTextColor.RED));
            return;
        }

        BankAccountView account = bankService.account(player.getUniqueId());
        BigDecimal wallet = BigDecimal.valueOf(economy.getBalance(player.getUniqueId()))
            .max(BigDecimal.ZERO);
        BigDecimal bankBal = account.balance();
        BigDecimal cap = account.balanceCap();
        BigDecimal remaining = cap.subtract(bankBal).max(BigDecimal.ZERO);

        ClickCallback.Options opts = BankDialog.oneTimeOpts();
        ClickCallback.Options unlimitedOpts = ClickCallback.Options.builder()
            .uses(ClickCallback.UNLIMITED_USES)
            .lifetime(Duration.ofMinutes(10))
            .build();

        ActionButton btn10  = presetBtn("10%",  pct(wallet, 10),  bankService, storageService, economy, upgradeRegistry, settings, opts);
        ActionButton btn25  = presetBtn("25%",  pct(wallet, 25),  bankService, storageService, economy, upgradeRegistry, settings, opts);
        ActionButton btn50  = presetBtn("50%",  pct(wallet, 50),  bankService, storageService, economy, upgradeRegistry, settings, opts);
        ActionButton btnAll = presetBtn("All",  wallet,           bankService, storageService, economy, upgradeRegistry, settings, opts);

        ActionButton confirmBtn = ActionButton.builder(Component.text("Confirm ↵").color(NamedTextColor.GREEN))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                String raw = view.getText(AMOUNT_KEY);
                BigDecimal amount = parseAmount(p, raw);
                if (amount == null) {
                    BankDepositDialog.show(p, bankService, storageService, economy, upgradeRegistry, settings);
                    return;
                }
                doDeposit(p, amount, bankService, storageService, economy, upgradeRegistry, settings);
            }, unlimitedOpts))
            .build();

        ActionButton backBtn = ActionButton.builder(Component.text("← Back"))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                BankDialog.show(p, bankService, storageService, economy, upgradeRegistry, settings);
            }, opts))
            .build();

        Dialog dialog = Dialog.create(factory ->
            factory.empty()
                .base(DialogBase.builder(Component.text("Deposit"))
                    .body(List.of(
                        DialogBody.plainMessage(Component.text(
                            "Wallet: " + economy.format(wallet.doubleValue()))),
                        DialogBody.plainMessage(Component.text(
                            "Bank: " + economy.format(bankBal.doubleValue())
                            + " / " + economy.format(cap.doubleValue()))),
                        DialogBody.plainMessage(Component.text(
                            "Remaining cap: " + economy.format(remaining.doubleValue())))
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
        GuiSettings.BankDialogSettings settings,
        ClickCallback.Options opts
    ) {
        return ActionButton.builder(Component.text(label).color(NamedTextColor.GREEN))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                    p.sendMessage(Component.text("Nothing to deposit.", NamedTextColor.RED));
                    BankDialog.show(p, bankService, storageService, economy, upgradeRegistry, settings);
                    return;
                }
                doDeposit(p, amount, bankService, storageService, economy, upgradeRegistry, settings);
            }, opts))
            .build();
    }

    static void doDeposit(
        Player player, BigDecimal amount,
        HavenVaultBankService bankService, HavenVaultStorageService storageService,
        HavenEconomyService economy, UpgradeRegistry upgradeRegistry,
        GuiSettings.BankDialogSettings settings
    ) {
        VaultResult<BankAccountView> result = bankService.deposit(player.getUniqueId(), amount);
        if (result.succeeded()) {
            result.value().ifPresent(acc ->
                player.sendMessage(Component.text(
                    "Deposited " + economy.format(amount.doubleValue())
                    + ". Bank: " + economy.format(acc.balance().doubleValue()),
                    NamedTextColor.GREEN)));
        } else {
            player.sendMessage(Component.text("Deposit failed: " + result.message(), NamedTextColor.RED));
        }
        BankDialog.show(player, bankService, storageService, economy, upgradeRegistry, settings);
    }

    private static BigDecimal pct(BigDecimal base, int percent) {
        return base.multiply(BigDecimal.valueOf(percent))
            .divide(BigDecimal.valueOf(100), 2, RoundingMode.FLOOR);
    }

    static BigDecimal parseAmount(Player player, String raw) {
        if (raw == null || raw.isBlank()) {
            player.sendMessage(Component.text("Enter an amount.", NamedTextColor.RED));
            return null;
        }
        try {
            BigDecimal amount = new BigDecimal(raw.trim());
            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                player.sendMessage(Component.text("Amount must be positive.", NamedTextColor.RED));
                return null;
            }
            return amount;
        } catch (NumberFormatException e) {
            player.sendMessage(Component.text("Invalid amount: " + raw, NamedTextColor.RED));
            return null;
        }
    }
}
