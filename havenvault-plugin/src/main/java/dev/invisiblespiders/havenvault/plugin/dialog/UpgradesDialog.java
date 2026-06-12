package dev.invisiblespiders.havenvault.plugin.dialog;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeDefinition;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeEffect;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRequirement;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

public final class UpgradesDialog {

    private UpgradesDialog() {}

    public static void show(
        Player player,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        UpgradeRegistry upgradeRegistry,
        GuiSettings.BankDialogSettings settings
    ) {
        List<String> purchased = bankService.purchasedUpgrades(player.getUniqueId());
        List<UpgradeDefinition> upgrades = upgradeRegistry.all();

        List<ActionButton> buttons = new ArrayList<>();
        for (UpgradeDefinition def : upgrades) {
            boolean owned = purchased.contains(def.id());
            boolean canAfford = !owned && def.requirements().stream()
                .allMatch(r -> r.isMet(player, economy));

            Component label;
            if (owned) {
                label = Component.text("✔ " + def.displayName()).color(NamedTextColor.GRAY);
            } else if (canAfford) {
                label = Component.text("⬆ " + def.displayName()).color(NamedTextColor.GREEN);
            } else {
                label = Component.text("✘ " + def.displayName()).color(NamedTextColor.RED);
            }

            String defId = def.id();
            buttons.add(ActionButton.builder(label)
                .tooltip(buildTooltip(def, owned, canAfford, player, economy))
                .action(DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) return;
                    handlePurchase(p, defId, upgradeRegistry, bankService, storageService, economy);
                    UpgradesDialog.show(p, bankService, storageService, economy, upgradeRegistry, settings);
                }, BankDialog.oneTimeOpts()))
                .build());
        }

        ActionButton bankBtn = ActionButton.builder(Component.text("← Bank"))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                BankDialog.show(p, bankService, storageService, economy, upgradeRegistry, settings);
            }, BankDialog.oneTimeOpts()))
            .build();

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text(
            "  ✔ = owned   ⬆ = available   ✘ = requirements not met"
        ).color(NamedTextColor.GRAY)));
        if (upgrades.isEmpty()) {
            body.add(DialogBody.plainMessage(Component.text("No upgrades configured.")));
        }

        Dialog dialog = Dialog.create(factory ->
            factory.empty()
                .base(DialogBase.builder(Component.text("Upgrades"))
                    .body(body)
                    .afterAction(DialogBase.DialogAfterAction.CLOSE)
                    .build())
                .type(buttons.isEmpty()
                    ? DialogType.notice(bankBtn)
                    : DialogType.multiAction(buttons, bankBtn, 2))
        );

        player.showDialog(dialog);
    }

    private static Component buildTooltip(
        UpgradeDefinition def, boolean owned, boolean canAfford,
        Player player, HavenEconomyService economy
    ) {
        if (!def.description().isEmpty()) {
            Component desc = Component.text(def.description());
            if (owned) return desc.append(Component.newline())
                .append(Component.text("Already owned", NamedTextColor.GRAY));
            if (!canAfford) {
                List<String> missing = def.requirements().stream()
                    .filter(r -> !r.isMet(player, economy))
                    .map(UpgradeRequirement::describe)
                    .toList();
                Component tip = desc;
                for (String m : missing) {
                    tip = tip.append(Component.newline())
                        .append(Component.text("✘ " + m, NamedTextColor.RED));
                }
                return tip;
            }
            return desc;
        }
        if (owned) return Component.text("Already owned", NamedTextColor.GRAY);
        if (!canAfford) {
            List<String> missing = def.requirements().stream()
                .filter(r -> !r.isMet(player, economy))
                .map(UpgradeRequirement::describe)
                .toList();
            Component tip = Component.empty();
            for (String m : missing) {
                tip = tip.append(Component.text("✘ " + m, NamedTextColor.RED)).append(Component.newline());
            }
            return tip;
        }
        Component costs = Component.empty();
        for (UpgradeRequirement req : def.requirements()) {
            costs = costs.append(Component.text(req.describe())).append(Component.newline());
        }
        return costs;
    }

    private static void handlePurchase(
        Player player, String upgradeId,
        UpgradeRegistry upgradeRegistry,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy
    ) {
        UpgradeDefinition def = upgradeRegistry.find(upgradeId);
        if (def == null) {
            player.sendMessage(Component.text("Unknown upgrade.", NamedTextColor.RED));
            return;
        }

        if (bankService.purchasedUpgrades(player.getUniqueId()).contains(upgradeId)) {
            player.sendMessage(Component.text(
                "You already own " + def.displayName() + ".", NamedTextColor.RED));
            return;
        }

        for (UpgradeRequirement req : def.requirements()) {
            if (!req.isMet(player, economy)) {
                player.sendMessage(Component.text(
                    "Requirement not met: " + req.describe(), NamedTextColor.RED));
                return;
            }
        }

        for (UpgradeRequirement req : def.requirements()) {
            req.consume(player, economy);
        }

        for (UpgradeEffect effect : def.effects()) {
            effect.apply(player.getUniqueId(), bankService, storageService);
        }

        VaultResult<?> record = bankService.recordUpgrade(player.getUniqueId(), upgradeId);
        if (record.succeeded()) {
            player.sendMessage(Component.text(
                "Upgrade purchased: " + def.displayName(), NamedTextColor.GREEN));
        } else {
            player.sendMessage(Component.text(
                "Failed to record upgrade: " + record.message(), NamedTextColor.RED));
        }
    }
}
