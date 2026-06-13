package dev.invisiblespiders.havenvault.plugin.dialog;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.MoneyFormatter;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimChunkUpgradeService;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionRecord;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankAnnouncements;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankHistorySettings;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankLedgerResult;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankMilestoneSnapshot;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

public final class ServerBankDialog {

    private static final String AMOUNT_KEY = "amount";
    private static final String SOURCE_KEY = "source_from_bank";

    public enum FundingSource {
        WALLET,
        BANK
    }

    enum DonationPreset {
        PERCENT,
        ALL,
        TOP_UP
    }

    private ServerBankDialog() {}

    public static void show(
        Player player,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        ServerBankService serverBankService,
        MoneyFormatter moneyFormatter,
        UpgradeRegistry upgradeRegistry,
        GuiSettings.BankDialogSettings bankSettings,
        GuiSettings.ServerBankDialogSettings settings,
        Messages messages
    ) {
        show(player, bankService, storageService, economy, serverBankService, moneyFormatter, upgradeRegistry,
            bankSettings, settings, FundingSource.BANK, ServerBankHistorySettings.defaults(), messages, null);
    }

    public static void show(
        Player player,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        ServerBankService serverBankService,
        MoneyFormatter moneyFormatter,
        UpgradeRegistry upgradeRegistry,
        GuiSettings.BankDialogSettings bankSettings,
        GuiSettings.ServerBankDialogSettings settings,
        FundingSource fundingSource,
        Messages messages
    ) {
        show(player, bankService, storageService, economy, serverBankService, moneyFormatter, upgradeRegistry,
            bankSettings, settings, fundingSource, ServerBankHistorySettings.defaults(), messages, null);
    }

    public static void show(
        Player player,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        ServerBankService serverBankService,
        MoneyFormatter moneyFormatter,
        UpgradeRegistry upgradeRegistry,
        GuiSettings.BankDialogSettings bankSettings,
        GuiSettings.ServerBankDialogSettings settings,
        FundingSource fundingSource,
        ServerBankHistorySettings historySettings,
        Messages messages
    ) {
        show(player, bankService, storageService, economy, serverBankService, moneyFormatter, upgradeRegistry,
            bankSettings, settings, fundingSource, historySettings, messages, null);
    }

    public static void show(
        Player player,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        ServerBankService serverBankService,
        MoneyFormatter moneyFormatter,
        UpgradeRegistry upgradeRegistry,
        GuiSettings.BankDialogSettings bankSettings,
        GuiSettings.ServerBankDialogSettings settings,
        FundingSource fundingSource,
        ServerBankHistorySettings historySettings,
        Messages messages,
        ClaimChunkUpgradeService claimUpgradeService
    ) {
        BankAccountView account = bankService.account(player.getUniqueId());
        VaultResult<ServerBankBalanceRecord> serverBalanceResult = serverBankService.balance();
        if (!serverBalanceResult.succeeded()) {
            messages.sendComponent(player, "server-bank.failed", "&cServer Bank failed: {reason}",
                Map.of("reason", serverBalanceResult.message()));
            return;
        }

        BigDecimal bankBalance = account.balance();
        BigDecimal walletBalance = walletBalance(player, economy);
        BigDecimal serverBalance = serverBalanceResult.value().orElseThrow().balance();
        ServerBankMilestoneSnapshot snapshot = serverBankService.milestoneSnapshot();
        Map<String, String> vars = vars(moneyFormatter, bankBalance, walletBalance, serverBalance, snapshot);

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(settings.component(player, settings.walletBalanceLine, vars)));
        body.add(DialogBody.plainMessage(settings.component(player, settings.bankBalanceLine, vars)));
        body.add(DialogBody.plainMessage(settings.component(player, settings.serverBalanceLine, vars)));
        body.add(DialogBody.plainMessage(settings.component(player, settings.bonusInterestLine, vars)));
        body.add(DialogBody.plainMessage(settings.component(
            player,
            snapshot.next().isPresent() ? settings.nextMilestoneLine : settings.maxMilestoneLine,
            vars
        )));
        appendContributions(player, body, serverBankService, moneyFormatter, settings, historySettings);

        ClickCallback.Options opts = BankDialog.oneTimeOpts();
        ClickCallback.Options unlimitedOpts = ClickCallback.Options.builder()
            .uses(ClickCallback.UNLIMITED_USES)
            .lifetime(Duration.ofMinutes(10))
            .build();

        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(presetBtn(player, settings.deposit10Label, DonationPreset.PERCENT, 10, bankService, storageService,
            economy, serverBankService, moneyFormatter, upgradeRegistry, bankSettings, settings, fundingSource,
            historySettings, messages, opts, claimUpgradeService));
        buttons.add(presetBtn(player, settings.deposit25Label, DonationPreset.PERCENT, 25, bankService, storageService,
            economy, serverBankService, moneyFormatter, upgradeRegistry, bankSettings, settings, fundingSource,
            historySettings, messages, opts, claimUpgradeService));
        buttons.add(presetBtn(player, settings.deposit50Label, DonationPreset.PERCENT, 50, bankService, storageService,
            economy, serverBankService, moneyFormatter, upgradeRegistry, bankSettings, settings, fundingSource,
            historySettings, messages, opts, claimUpgradeService));
        buttons.add(presetBtn(player, settings.depositAllLabel, DonationPreset.ALL, 0, bankService, storageService,
            economy, serverBankService, moneyFormatter, upgradeRegistry, bankSettings, settings, fundingSource,
            historySettings, messages, opts, claimUpgradeService));
        if (topUpAmount(bankBalance, snapshot.remainingToNext()).isPresent()
            || topUpAmount(walletBalance, snapshot.remainingToNext()).isPresent()) {
            buttons.add(presetBtn(player, settings.topUpLabel, DonationPreset.TOP_UP, 0, bankService, storageService,
                economy, serverBankService, moneyFormatter, upgradeRegistry, bankSettings, settings, fundingSource,
                historySettings, messages, opts, claimUpgradeService));
        }

        ActionButton confirmBtn = ActionButton.builder(settings.component(player, settings.confirmLabel, Map.of())
                .color(NamedTextColor.GREEN))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                FundingSource selectedSource = selectedFundingSource(view.getBoolean(SOURCE_KEY), fundingSource);
                BigDecimal amount = BankDepositDialog.parseAmount(p, view.getText(AMOUNT_KEY), messages);
                if (amount == null) {
                    ServerBankDialog.show(p, bankService, storageService, economy, serverBankService, moneyFormatter,
                        upgradeRegistry, bankSettings, settings, selectedSource, historySettings, messages,
                        claimUpgradeService);
                    return;
                }
                donate(p, amount, bankService, storageService, economy, serverBankService, moneyFormatter,
                    upgradeRegistry, bankSettings, settings, selectedSource, historySettings, messages,
                    claimUpgradeService);
            }, unlimitedOpts))
            .build();
        buttons.add(confirmBtn);

        ActionButton backBtn = ActionButton.builder(settings.component(player, settings.backLabel, Map.of()))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                BankDialog.show(p, bankService, storageService, economy, moneyFormatter,
                    upgradeRegistry, serverBankService, bankSettings, settings, messages, claimUpgradeService);
            }, opts))
            .build();

        Dialog dialog = Dialog.create(factory ->
            factory.empty()
                .base(DialogBase.builder(settings.component(player, settings.title, Map.of()))
                    .body(body)
                    .inputs(List.of(
                        DialogInput.bool(SOURCE_KEY, settings.component(player, settings.sourceToggleLabel, Map.of()),
                            fundingSource == FundingSource.BANK, settings.sourceBankLabel, settings.sourceWalletLabel),
                        DialogInput.text(AMOUNT_KEY, settings.component(player, settings.customAmountLabel, Map.of()))
                            .maxLength(20)
                            .build()
                    ))
                    .afterAction(DialogBase.DialogAfterAction.CLOSE)
                    .build())
                .type(DialogType.multiAction(buttons, backBtn, 2))
        );

        player.showDialog(dialog);
    }

    static Optional<BigDecimal> topUpAmount(BigDecimal bankBalance, Optional<BigDecimal> remainingToNext) {
        if (remainingToNext.isEmpty()) return Optional.empty();
        BigDecimal remaining = remainingToNext.orElseThrow();
        if (remaining.compareTo(BigDecimal.ZERO) <= 0) return Optional.empty();
        if (bankBalance.compareTo(remaining) < 0) return Optional.empty();
        return Optional.of(remaining);
    }

    static BigDecimal availableDonationBalance(
        FundingSource fundingSource,
        BigDecimal bankBalance,
        BigDecimal walletBalance
    ) {
        return fundingSource == FundingSource.WALLET ? walletBalance : bankBalance;
    }

    static FundingSource selectedFundingSource(Boolean useBank, FundingSource fallback) {
        if (useBank == null) return fallback;
        return useBank ? FundingSource.BANK : FundingSource.WALLET;
    }

    static List<String> inputKeys() {
        return List.of(AMOUNT_KEY, SOURCE_KEY);
    }

    static Map<String, String> contributionVars(
        MoneyFormatter moneyFormatter,
        ServerBankTransactionRecord transaction
    ) {
        Map<String, String> vars = new HashMap<>();
        vars.put("transaction_id", String.valueOf(transaction.id()));
        vars.put("player", transaction.playerName().orElse("Unknown"));
        moneyFormatter.putVars(vars, "amount", transaction.amount());
        vars.put("source", contributionSource(transaction.reason().orElse("")));
        vars.put("created_at", transaction.createdAt().toString());
        return vars;
    }

    private static void appendContributions(
        Player player,
        List<DialogBody> body,
        ServerBankService serverBankService,
        MoneyFormatter moneyFormatter,
        GuiSettings.ServerBankDialogSettings settings,
        ServerBankHistorySettings historySettings
    ) {
        body.add(DialogBody.plainMessage(settings.component(player, settings.contributionsHeading, Map.of())));
        VaultResult<List<ServerBankTransactionRecord>> result =
            serverBankService.recentPlayerContributions(historySettings.publicContributionsLimit());
        if (!result.succeeded()) {
            body.add(DialogBody.plainMessage(settings.component(player, settings.contributionsUnavailable, Map.of())));
            return;
        }
        List<ServerBankTransactionRecord> contributions = result.value().orElse(List.of());
        if (contributions.isEmpty()) {
            body.add(DialogBody.plainMessage(settings.component(player, settings.contributionsEmpty, Map.of())));
            return;
        }
        for (ServerBankTransactionRecord contribution : contributions) {
            body.add(DialogBody.plainMessage(settings.component(
                player,
                settings.contributionRowFormat,
                contributionVars(moneyFormatter, contribution)
            )));
        }
    }

    static Optional<BigDecimal> presetAmount(
        DonationPreset preset,
        int percent,
        FundingSource fundingSource,
        BigDecimal bankBalance,
        BigDecimal walletBalance,
        Optional<BigDecimal> remainingToNext
    ) {
        BigDecimal availableBalance = availableDonationBalance(fundingSource, bankBalance, walletBalance);
        BigDecimal amount = switch (preset) {
            case PERCENT -> pct(availableBalance, percent);
            case ALL -> availableBalance;
            case TOP_UP -> topUpAmount(availableBalance, remainingToNext).orElse(BigDecimal.ZERO);
        };
        if (amount.compareTo(BigDecimal.ZERO) <= 0) return Optional.empty();
        return Optional.of(amount);
    }

    private static String contributionSource(String reason) {
        return switch (reason) {
            case "donation" -> "wallet";
            case "bank-transfer" -> "bank";
            default -> reason.isBlank() ? "unknown" : reason;
        };
    }

    private static ActionButton presetBtn(
        Player player,
        String label,
        DonationPreset preset,
        int percent,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        ServerBankService serverBankService,
        MoneyFormatter moneyFormatter,
        UpgradeRegistry upgradeRegistry,
        GuiSettings.BankDialogSettings bankSettings,
        GuiSettings.ServerBankDialogSettings settings,
        FundingSource fundingSource,
        ServerBankHistorySettings historySettings,
        Messages messages,
        ClickCallback.Options opts,
        ClaimChunkUpgradeService claimUpgradeService
    ) {
        return ActionButton.builder(settings.component(player, label, Map.of()).color(NamedTextColor.GREEN))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                FundingSource selectedSource = selectedFundingSource(view.getBoolean(SOURCE_KEY), fundingSource);
                BankAccountView currentAccount = bankService.account(p.getUniqueId());
                BigDecimal currentWalletBalance = walletBalance(p, economy);
                ServerBankMilestoneSnapshot currentSnapshot = serverBankService.milestoneSnapshot();
                Optional<BigDecimal> amount = presetAmount(preset, percent, selectedSource, currentAccount.balance(),
                    currentWalletBalance, currentSnapshot.remainingToNext());
                if (amount.isEmpty()) {
                    messages.sendComponent(p, "bank.deposit-nothing", "&cNothing to deposit.");
                    ServerBankDialog.show(p, bankService, storageService, economy, serverBankService, moneyFormatter,
                        upgradeRegistry, bankSettings, settings, selectedSource, historySettings, messages,
                        claimUpgradeService);
                    return;
                }
                donate(p, amount.orElseThrow(), bankService, storageService, economy, serverBankService, moneyFormatter,
                    upgradeRegistry, bankSettings, settings, selectedSource, historySettings, messages,
                    claimUpgradeService);
            }, opts))
            .build();
    }

    private static void donate(
        Player player,
        BigDecimal amount,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        ServerBankService serverBankService,
        MoneyFormatter moneyFormatter,
        UpgradeRegistry upgradeRegistry,
        GuiSettings.BankDialogSettings bankSettings,
        GuiSettings.ServerBankDialogSettings settings,
        FundingSource fundingSource,
        ServerBankHistorySettings historySettings,
        Messages messages,
        ClaimChunkUpgradeService claimUpgradeService
    ) {
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            messages.sendComponent(player, "bank.deposit-nothing", "&cNothing to deposit.");
            return;
        }
        VaultResult<ServerBankLedgerResult> result = fundingSource == FundingSource.WALLET
            ? serverBankService.donateDetailed(player.getUniqueId(), player.getName(), amount)
            : serverBankService.donateFromBank(player.getUniqueId(), player.getName(), amount);
        if (result.succeeded()) {
            result.value().ifPresent(ledger -> {
                Map<String, String> messageVars = new HashMap<>();
                moneyFormatter.putVars(messageVars, "amount", amount);
                moneyFormatter.putVars(messageVars, "balance", ledger.balance().balance());
                if (fundingSource == FundingSource.WALLET) {
                    messages.sendComponent(player, "server-bank.deposit-success",
                        "&aDonated &f{amount}&a to the Server Bank. Balance: &f{balance}",
                        messageVars);
                } else {
                    messages.sendComponent(player, "server-bank.bank-transfer-success",
                        "&aMoved &f{amount}&a from Your Bank to the Server Bank. Server Balance: &f{balance}",
                        messageVars);
                }
                ServerBankAnnouncements.announce(player.getServer(), messages, moneyFormatter, ledger.milestoneChange());
            });
        } else if (result.failure().filter(failure -> failure == VaultFailure.INSUFFICIENT_FUNDS).isPresent()) {
            if (fundingSource == FundingSource.WALLET) {
                messages.sendComponent(player, "server-bank.insufficient-wallet", "&cInsufficient wallet balance.");
            } else {
                messages.sendComponent(player, "server-bank.insufficient-bank", "&cInsufficient Bank Balance.");
            }
        } else {
            messages.sendComponent(player, "server-bank.deposit-failed", "&cServer-bank deposit failed: {reason}",
                Map.of("reason", result.message()));
        }
        ServerBankDialog.show(player, bankService, storageService, economy, serverBankService, moneyFormatter,
            upgradeRegistry, bankSettings, settings, fundingSource, historySettings, messages, claimUpgradeService);
    }

    private static Map<String, String> vars(
        MoneyFormatter moneyFormatter,
        BigDecimal bankBalance,
        BigDecimal walletBalance,
        BigDecimal serverBalance,
        ServerBankMilestoneSnapshot snapshot
    ) {
        Map<String, String> vars = new HashMap<>();
        moneyFormatter.putVars(vars, "bank_balance", bankBalance);
        moneyFormatter.putVars(vars, "wallet", walletBalance);
        moneyFormatter.putVars(vars, "server_bank", serverBalance);
        snapshot.remainingToNext().ifPresentOrElse(
            remaining -> moneyFormatter.putVars(vars, "remaining", remaining),
            () -> moneyFormatter.putVars(vars, "remaining", BigDecimal.ZERO)
        );
        snapshot.next().ifPresentOrElse(
            next -> {
                vars.put("next_milestone", next.displayName());
                moneyFormatter.putVars(vars, "next_milestone_amount", next.amount());
            },
            () -> {
                vars.put("next_milestone", "None");
                moneyFormatter.putVars(vars, "next_milestone_amount", BigDecimal.ZERO);
            }
        );
        vars.put("bonus_rate", formatRate(snapshot.bonusInterestRate()));
        vars.put("bonus_rate_raw", snapshot.bonusInterestRate().toPlainString());
        return vars;
    }

    private static BigDecimal pct(BigDecimal base, int percent) {
        return base.multiply(BigDecimal.valueOf(percent))
            .divide(BigDecimal.valueOf(100), 2, RoundingMode.FLOOR);
    }

    private static BigDecimal walletBalance(Player player, HavenEconomyService economy) {
        if (economy == null) return BigDecimal.ZERO;
        try {
            return BigDecimal.valueOf(economy.getBalance(player.getUniqueId())).max(BigDecimal.ZERO);
        } catch (RuntimeException exception) {
            return BigDecimal.ZERO;
        }
    }

    private static String formatRate(BigDecimal rate) {
        return rate.multiply(BigDecimal.valueOf(100)).stripTrailingZeros().toPlainString() + "%";
    }
}
