package dev.invisiblespiders.havenvault.plugin.dialog;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.MoneyFormatter;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionRecord;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankHistorySettings;
import dev.invisiblespiders.havenvault.plugin.service.ServerBankService;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

public final class ServerBankContributionHistoryDialog {

    private ServerBankContributionHistoryDialog() {}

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
        ServerBankDialog.FundingSource fundingSource,
        ServerBankHistorySettings historySettings,
        Messages messages
    ) {
        VaultResult<List<ServerBankTransactionRecord>> result =
            serverBankService.recentPlayerContributions(historySettings.publicContributionsLimit());
        List<DialogBody> body = historyLines(player, moneyFormatter, settings, result).stream()
            .<DialogBody>map(DialogBody::plainMessage)
            .toList();
        ActionButton backButton = ActionButton.builder(settings.component(player, settings.backLabel, Map.of()))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                ServerBankDialog.show(p, bankService, storageService, economy, serverBankService, moneyFormatter,
                    upgradeRegistry, bankSettings, settings, fundingSource, historySettings, messages);
            }, BankDialog.oneTimeOpts()))
            .build();

        Dialog dialog = Dialog.create(factory ->
            factory.empty()
                .base(DialogBase.builder(settings.component(player, settings.contributionsTitle, Map.of()))
                    .body(body)
                    .afterAction(DialogBase.DialogAfterAction.CLOSE)
                    .build())
                .type(historyType(backButton))
        );
        player.showDialog(dialog);
    }

    static DialogType historyType(ActionButton backButton) {
        return DialogType.notice(backButton);
    }

    static boolean usesNoticeDialogType() {
        return true;
    }

    static List<Component> historyLines(
        Player player,
        MoneyFormatter moneyFormatter,
        GuiSettings.ServerBankDialogSettings settings,
        VaultResult<List<ServerBankTransactionRecord>> result
    ) {
        List<Component> lines = new ArrayList<>();
        lines.add(settings.component(player, settings.contributionsHeading, Map.of()));
        if (!result.succeeded()) {
            lines.add(settings.component(player, settings.contributionsUnavailable, Map.of()));
            return List.copyOf(lines);
        }
        List<ServerBankTransactionRecord> contributions = result.value().orElse(List.of());
        if (contributions.isEmpty()) {
            lines.add(settings.component(player, settings.contributionsEmpty, Map.of()));
            return List.copyOf(lines);
        }
        for (ServerBankTransactionRecord contribution : contributions) {
            lines.add(settings.component(
                player,
                settings.contributionRowFormat,
                ServerBankDialog.contributionVars(moneyFormatter, contribution)
            ));
        }
        return List.copyOf(lines);
    }
}
