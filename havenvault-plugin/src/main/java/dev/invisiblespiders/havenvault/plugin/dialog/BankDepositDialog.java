package dev.invisiblespiders.havenvault.plugin.dialog;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.MoneyFormatter;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimChunkUpgradeService;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.service.ServerBankService;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
        MoneyFormatter moneyFormatter,
        UpgradeRegistry upgradeRegistry,
        GuiSettings.BankDialogSettings settings,
        Messages messages,
        ClaimChunkUpgradeService claimUpgradeService
    ) {
        show(player, bankService, storageService, economy, moneyFormatter, upgradeRegistry,
            null, null, settings, null, messages, claimUpgradeService);
    }

    public static void show(
        Player player,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        MoneyFormatter moneyFormatter,
        UpgradeRegistry upgradeRegistry,
        ServerBankService serverBankService,
        GuiSettings.BankDialogSettings settings,
        GuiSettings.ServerBankDialogSettings serverBankSettings,
        Messages messages
    ) {
        show(player, bankService, storageService, economy, moneyFormatter, upgradeRegistry,
            serverBankService, null, settings, serverBankSettings, messages, null);
    }

    public static void show(
        Player player,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        MoneyFormatter moneyFormatter,
        UpgradeRegistry upgradeRegistry,
        ServerBankService serverBankService,
        HavenVaultArmoryService armoryService,
        GuiSettings.BankDialogSettings settings,
        GuiSettings.ServerBankDialogSettings serverBankSettings,
        Messages messages,
        ClaimChunkUpgradeService claimUpgradeService
    ) {
        if (economy == null) {
            messages.sendComponent(player, "bank.economy-unavailable", "&cEconomy is unavailable.");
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

        ActionButton btn10  = presetBtn(player, "10%", pct(wallet, 10), bankService, storageService, economy, moneyFormatter, upgradeRegistry, serverBankService, armoryService, settings, serverBankSettings, messages, opts, claimUpgradeService);
        ActionButton btn25  = presetBtn(player, "25%", pct(wallet, 25), bankService, storageService, economy, moneyFormatter, upgradeRegistry, serverBankService, armoryService, settings, serverBankSettings, messages, opts, claimUpgradeService);
        ActionButton btn50  = presetBtn(player, "50%", pct(wallet, 50), bankService, storageService, economy, moneyFormatter, upgradeRegistry, serverBankService, armoryService, settings, serverBankSettings, messages, opts, claimUpgradeService);
        ActionButton btnAll = presetBtn(player, settings.presetAllLabel, wallet, bankService, storageService, economy, moneyFormatter, upgradeRegistry, serverBankService, armoryService, settings, serverBankSettings, messages, opts, claimUpgradeService);

        ActionButton confirmBtn = ActionButton.builder(settings.component(player, settings.confirmLabel, Map.of()).color(NamedTextColor.GREEN))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                String raw = view.getText(AMOUNT_KEY);
                BigDecimal amount = parseAmount(p, raw, messages);
                if (amount == null) {
                    BankDepositDialog.show(p, bankService, storageService, economy, moneyFormatter,
                        upgradeRegistry, serverBankService, armoryService, settings, serverBankSettings, messages,
                        claimUpgradeService);
                    return;
                }
                doDeposit(p, amount, bankService, storageService, economy, moneyFormatter,
                    upgradeRegistry, serverBankService, armoryService, settings, serverBankSettings, messages,
                    claimUpgradeService);
            }, unlimitedOpts))
            .build();

        ActionButton backBtn = ActionButton.builder(settings.component(player, settings.backLabel, Map.of()))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                BankDialog.show(p, bankService, storageService, economy, moneyFormatter,
                    upgradeRegistry, serverBankService, armoryService, settings, serverBankSettings, messages,
                    claimUpgradeService);
            }, opts))
            .build();

        Dialog dialog = Dialog.create(factory ->
            factory.empty()
                .base(DialogBase.builder(settings.component(player, settings.depositTitle, Map.of()))
                    .body(List.of(
                        DialogBody.plainMessage(settings.component(player, settings.walletLine,
                            moneyVars(moneyFormatter, "wallet", wallet))),
                        DialogBody.plainMessage(settings.component(player, settings.balanceLine,
                            moneyVars(moneyFormatter, "balance", bankBal, "cap", cap))),
                        DialogBody.plainMessage(settings.component(player, settings.remainingCapLine,
                            moneyVars(moneyFormatter, "remaining", remaining)))
                    ))
                    .inputs(List.of(
                        DialogInput.text(AMOUNT_KEY, settings.component(player, settings.customAmountLabel, Map.of()))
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
        Player player,
        String label, BigDecimal amount,
        HavenVaultBankService bankService, HavenVaultStorageService storageService,
        HavenEconomyService economy, MoneyFormatter moneyFormatter, UpgradeRegistry upgradeRegistry,
        ServerBankService serverBankService,
        HavenVaultArmoryService armoryService,
        GuiSettings.BankDialogSettings settings,
        GuiSettings.ServerBankDialogSettings serverBankSettings,
        Messages messages,
        ClickCallback.Options opts,
        ClaimChunkUpgradeService claimUpgradeService
    ) {
        return ActionButton.builder(settings.component(player, label, Map.of()).color(NamedTextColor.GREEN))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                    messages.sendComponent(p, "bank.deposit-nothing", "&cNothing to deposit.");
                    BankDialog.show(p, bankService, storageService, economy, moneyFormatter,
                        upgradeRegistry, serverBankService, armoryService, settings, serverBankSettings, messages,
                        claimUpgradeService);
                    return;
                }
                doDeposit(p, amount, bankService, storageService, economy, moneyFormatter,
                    upgradeRegistry, serverBankService, armoryService, settings, serverBankSettings, messages,
                    claimUpgradeService);
            }, opts))
            .build();
    }

    static void doDeposit(
        Player player, BigDecimal amount,
        HavenVaultBankService bankService, HavenVaultStorageService storageService,
        HavenEconomyService economy, MoneyFormatter moneyFormatter, UpgradeRegistry upgradeRegistry,
        ServerBankService serverBankService,
        HavenVaultArmoryService armoryService,
        GuiSettings.BankDialogSettings settings,
        GuiSettings.ServerBankDialogSettings serverBankSettings,
        Messages messages,
        ClaimChunkUpgradeService claimUpgradeService
    ) {
        VaultResult<BankAccountView> result = bankService.deposit(player.getUniqueId(), amount);
        if (result.succeeded()) {
            result.value().ifPresent(acc ->
                messages.sendComponent(player, "bank.deposit-success",
                    "&aDeposited &f{amount}&a. Bank Balance: &f{balance}",
                    moneyVars(moneyFormatter, "amount", amount, "balance", acc.balance())));
        } else {
            messages.sendComponent(player, "bank.deposit-failed", "&cDeposit failed: {reason}",
                Map.of("reason", result.message()));
        }
        BankDialog.show(player, bankService, storageService, economy, moneyFormatter,
            upgradeRegistry, serverBankService, armoryService, settings, serverBankSettings, messages,
            claimUpgradeService);
    }

    private static Map<String, String> moneyVars(MoneyFormatter formatter, String key, BigDecimal amount) {
        return formatter.vars(key, amount);
    }

    private static Map<String, String> moneyVars(
        MoneyFormatter formatter, String firstKey, BigDecimal firstAmount, String secondKey, BigDecimal secondAmount
    ) {
        Map<String, String> vars = new HashMap<>();
        formatter.putVars(vars, firstKey, firstAmount);
        formatter.putVars(vars, secondKey, secondAmount);
        return vars;
    }

    private static BigDecimal pct(BigDecimal base, int percent) {
        return base.multiply(BigDecimal.valueOf(percent))
            .divide(BigDecimal.valueOf(100), 2, RoundingMode.FLOOR);
    }

    static BigDecimal parseAmount(Player player, String raw, Messages messages) {
        if (raw == null || raw.isBlank()) {
            messages.sendComponent(player, "bank.enter-amount", "&cEnter an amount.");
            return null;
        }
        try {
            BigDecimal amount = new BigDecimal(raw.trim());
            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                messages.sendComponent(player, "bank.amount-positive", "&cAmount must be positive.");
                return null;
            }
            return amount;
        } catch (NumberFormatException e) {
            messages.sendComponent(player, "bank.invalid-amount", "&cInvalid amount: {amount}",
                Map.of("amount", raw));
            return null;
        }
    }
}
