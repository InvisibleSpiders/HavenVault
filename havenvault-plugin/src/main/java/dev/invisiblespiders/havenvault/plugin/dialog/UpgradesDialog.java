package dev.invisiblespiders.havenvault.plugin.dialog;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.ArmorySlotsEffect;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeDefinition;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeContext;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeEffect;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRequirement;
import dev.invisiblespiders.havenvault.plugin.bank.MoneyFormatter;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimChunkUpgradeService;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimUpgradeConfig;
import dev.invisiblespiders.havenvault.plugin.claim.PurchaseResult;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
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
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

public final class UpgradesDialog {

    private UpgradesDialog() {}

    enum UpgradeAction {
        CONFIRM,
        EXPLAIN_LOCKED,
        DISABLED
    }

    public static void show(
        Player player,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenVaultArmoryService armoryService,
        HavenEconomyService economy,
        MoneyFormatter moneyFormatter,
        UpgradeRegistry upgradeRegistry,
        GuiSettings.BankDialogSettings settings,
        Messages messages,
        ClaimChunkUpgradeService claimUpgradeService
    ) {
        show(player, bankService, storageService, economy, moneyFormatter, upgradeRegistry,
            null, armoryService, settings, null, messages, claimUpgradeService);
    }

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
        show(player, bankService, storageService, null, economy, moneyFormatter, upgradeRegistry,
            settings, messages, claimUpgradeService);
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
        List<String> purchased = bankService.purchasedUpgrades(player.getUniqueId());
        List<UpgradeDefinition> upgrades = upgradeRegistry.all();
        UpgradeContext upgradeContext = new UpgradeContext(bankService, storageService, armoryService);

        List<ActionButton> buttons = new ArrayList<>();
        for (UpgradeDefinition def : upgrades) {
            boolean owned = purchased.contains(def.id());
            boolean requirementsMet = !owned && def.requirements().stream()
                .allMatch(r -> r.isMet(player, economy));
            Optional<VaultResult<Void>> effectFailure = !owned
                ? firstEffectFailure(def, player.getUniqueId(), upgradeContext)
                : Optional.empty();
            boolean effectsValid = !owned && effectFailure.isEmpty();
            boolean canAfford = requirementsMet && effectsValid;

            Component label;
            if (owned) {
                label = settings.component(player, settings.upgradesOwnedLabel, Map.of("name", def.displayName()));
            } else if (canAfford) {
                label = settings.component(player, settings.upgradesAvailableLabel, Map.of("name", def.displayName()));
            } else {
                label = settings.component(player, settings.upgradesLockedLabel, Map.of("name", def.displayName()));
            }

            String defId = def.id();
            UpgradeAction action = actionForUpgrade(owned, requirementsMet, effectsValid);
            buttons.add(ActionButton.builder(label)
                .tooltip(buildTooltip(def, owned, canAfford, effectFailure, player, economy, settings))
                .action(DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) return;
                    if (action == UpgradeAction.CONFIRM) {
                        showConfirm(p, defId, bankService, storageService, armoryService, economy, moneyFormatter,
                            upgradeRegistry, serverBankService, settings, serverBankSettings, messages, claimUpgradeService);
                    } else if (action == UpgradeAction.EXPLAIN_LOCKED) {
                        explainLocked(p, def, economy, effectFailure, messages);
                        UpgradesDialog.show(p, bankService, storageService, economy, moneyFormatter,
                            upgradeRegistry, serverBankService, armoryService, settings, serverBankSettings, messages, claimUpgradeService);
                    }
                }, BankDialog.oneTimeOpts()))
                .build());
        }

        if (claimUpgradeService != null && claimUpgradeService.isAvailable()) {
            ClaimUpgradeConfig claimCfg = claimUpgradeService.config();
            int currentLimit = claimUpgradeService.getCurrentLimit(player.getUniqueId());

            for (ClaimUpgradeConfig.BulkOption opt : claimCfg.bulkOptions()) {
                double cost = claimUpgradeService.computeCostForPlayer(currentLimit, opt.chunks(), opt.discount());
                String costLabel = formatClaimCost(claimCfg, moneyFormatter, cost, opt.chunks());
                String plural = opt.chunks() == 1 ? "Chunk" : "Chunks";
                String name = "+" + opt.chunks() + " " + plural + " - " + costLabel;
                UpgradeAction action = actionForClaimUpgrade(
                    player, economy, claimUpgradeService, opt.chunks(), opt.discount());
                Component label = action == UpgradeAction.CONFIRM
                    ? settings.component(player, settings.upgradesAvailableLabel, Map.of("name", name))
                    : settings.component(player, settings.upgradesLockedLabel, Map.of("name", name));

                Component tooltip = buildClaimTooltip(
                    claimCfg, moneyFormatter, currentLimit, opt.chunks(), opt.discount());

                buttons.add(ActionButton.builder(label)
                    .tooltip(tooltip)
                    .action(DialogAction.customClick((view, audience) -> {
                        if (!(audience instanceof Player p)) return;
                        if (action == UpgradeAction.EXPLAIN_LOCKED) {
                            messages.sendComponent(p, "upgrades.requirement-not-met",
                                "&cRequirement not met: {requirement}",
                                Map.of("requirement", costLabel));
                            UpgradesDialog.show(p, bankService, storageService, economy, moneyFormatter,
                                upgradeRegistry, serverBankService, armoryService, settings, serverBankSettings,
                                messages, claimUpgradeService);
                            return;
                        }
                        PurchaseResult result = claimUpgradeService.purchase(
                            p, economy, opt.chunks(), opt.discount());
                        sendClaimPurchaseResult(p, messages, opt.chunks(), result);
                        UpgradesDialog.show(p, bankService, storageService, economy, moneyFormatter,
                            upgradeRegistry, serverBankService, armoryService, settings, serverBankSettings, messages, claimUpgradeService);
                    }, BankDialog.oneTimeOpts()))
                    .build());
            }
        }

        ActionButton bankBtn = ActionButton.builder(settings.component(player, settings.backLabel, Map.of()))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                BankDialog.show(p, bankService, storageService, economy, moneyFormatter,
                    upgradeRegistry, serverBankService, armoryService, settings, serverBankSettings,
                    messages, claimUpgradeService);
            }, BankDialog.oneTimeOpts()))
            .build();

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(settings.component(player, settings.upgradesLegend, Map.of())
            .color(NamedTextColor.GRAY)));
        if (upgrades.isEmpty()) {
            body.add(DialogBody.plainMessage(settings.component(player, settings.upgradesEmpty, Map.of())));
        }

        Dialog dialog = Dialog.create(factory ->
            factory.empty()
                .base(DialogBase.builder(settings.component(player, settings.upgradesTitle, Map.of()))
                    .body(body)
                    .afterAction(DialogBase.DialogAfterAction.CLOSE)
                    .build())
                .type(buttons.isEmpty()
                    ? DialogType.notice(bankBtn)
                    : DialogType.multiAction(buttons, bankBtn, 2))
        );

        player.showDialog(dialog);
    }

    static UpgradeAction actionForUpgrade(boolean owned, boolean canAfford) {
        return actionForUpgrade(owned, canAfford, true);
    }

    static UpgradeAction actionForUpgrade(boolean owned, boolean requirementsMet, boolean effectsValid) {
        if (owned) return UpgradeAction.DISABLED;
        return requirementsMet && effectsValid ? UpgradeAction.CONFIRM : UpgradeAction.EXPLAIN_LOCKED;
    }

    static UpgradeAction actionForClaimUpgrade(
        Player player,
        HavenEconomyService economy,
        ClaimChunkUpgradeService claimUpgradeService,
        int chunks,
        double discount
    ) {
        return claimUpgradeService.canAfford(player, economy, chunks, discount)
            ? UpgradeAction.CONFIRM
            : UpgradeAction.EXPLAIN_LOCKED;
    }

    static void sendClaimPurchaseResult(
        Player player,
        Messages messages,
        int chunks,
        PurchaseResult result
    ) {
        if (result.success()) {
            messages.sendComponent(player, "upgrades.claim-purchase-success",
                "&aPurchased &f{chunks}&a claim chunk(s). New limit: &f{limit}&a.",
                Map.of(
                    "chunks", String.valueOf(chunks),
                    "limit", String.valueOf(result.newLimit()),
                    "cost", String.format(java.util.Locale.ROOT, "%.2f", result.cost())
                ));
            return;
        }
        messages.sendComponent(player, "upgrades.claim-purchase-failed",
            "&cClaim upgrade failed: {reason}",
            Map.of("reason", result.message() == null ? "unknown error" : result.message()));
    }

    private static void showConfirm(
        Player player,
        String upgradeId,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenVaultArmoryService armoryService,
        HavenEconomyService economy,
        MoneyFormatter moneyFormatter,
        UpgradeRegistry upgradeRegistry,
        ServerBankService serverBankService,
        GuiSettings.BankDialogSettings settings,
        GuiSettings.ServerBankDialogSettings serverBankSettings,
        Messages messages,
        ClaimChunkUpgradeService claimUpgradeService
    ) {
        UpgradeDefinition def = upgradeRegistry.find(upgradeId);
        if (def == null) {
            messages.sendComponent(player, "upgrades.unknown", "&cUnknown upgrade.");
            return;
        }

        ActionButton confirmBtn = ActionButton.builder(settings.component(
                player, settings.upgradesConfirmButton, Map.of("upgrade", def.displayName())))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                confirmPurchase(p, upgradeId, upgradeRegistry, bankService, storageService, armoryService, economy, messages);
                UpgradesDialog.show(p, bankService, storageService, economy, moneyFormatter,
                    upgradeRegistry, serverBankService, armoryService, settings, serverBankSettings, messages, claimUpgradeService);
            }, BankDialog.oneTimeOpts()))
            .build();

        ActionButton cancelBtn = ActionButton.builder(settings.component(
                player, settings.upgradesCancelButton, Map.of("upgrade", def.displayName())))
            .action(DialogAction.customClick((view, audience) -> {
                if (!(audience instanceof Player p)) return;
                UpgradesDialog.show(p, bankService, storageService, economy, moneyFormatter,
                    upgradeRegistry, serverBankService, armoryService, settings, serverBankSettings, messages, claimUpgradeService);
            }, BankDialog.oneTimeOpts()))
            .build();

        Map<String, String> vars = Map.of(
            "upgrade", def.displayName(),
            "description", def.description(),
            "requirements", requirementsText(def)
        );
        List<DialogBody> body = settings.upgradesConfirmBody.stream()
            .map(line -> {
                DialogBody bodyLine = DialogBody.plainMessage(settings.component(player, line, vars));
                return bodyLine;
            })
            .toList();

        Dialog dialog = Dialog.create(factory ->
            factory.empty()
                .base(DialogBase.builder(settings.component(player, settings.upgradesConfirmTitle, vars))
                    .body(body)
                    .afterAction(DialogBase.DialogAfterAction.CLOSE)
                    .build())
                .type(DialogType.multiAction(List.of(confirmBtn), cancelBtn, 1))
        );

        player.showDialog(dialog);
    }

    private static void explainLocked(
        Player player,
        UpgradeDefinition def,
        HavenEconomyService economy,
        Optional<VaultResult<Void>> effectFailure,
        Messages messages
    ) {
        String missing = String.join(", ", def.requirements().stream()
            .filter(requirement -> !requirement.isMet(player, economy))
            .map(UpgradeRequirement::describe)
            .toList());
        if (missing.isBlank() && effectFailure.isPresent()) {
            sendUpgradeFailure(player, messages, effectFailure.get());
            return;
        }
        if (missing.isBlank()) missing = def.displayName();
        messages.sendComponent(player, "upgrades.requirement-not-met", "&cRequirement not met: {requirement}",
            Map.of("requirement", missing));
    }

    private static String requirementsText(UpgradeDefinition def) {
        if (def.requirements().isEmpty()) return "None";
        return String.join("\n", def.requirements().stream()
            .map(UpgradeRequirement::describe)
            .toList());
    }

    private static Component buildTooltip(
        UpgradeDefinition def, boolean owned, boolean canAfford, Optional<VaultResult<Void>> effectFailure,
        Player player, HavenEconomyService economy, GuiSettings.BankDialogSettings settings
    ) {
        if (!def.description().isEmpty()) {
            Component desc = settings.component(player, def.description(), Map.of());
            if (owned) return desc.append(Component.newline())
                .append(settings.component(player, settings.upgradesOwnedTooltip, Map.of()));
            if (!canAfford) {
                List<String> missing = def.requirements().stream()
                    .filter(r -> !r.isMet(player, economy))
                    .map(UpgradeRequirement::describe)
                    .toList();
                Component tip = desc;
                for (String m : missing) {
                    tip = tip.append(Component.newline())
                        .append(settings.component(player, settings.upgradesMissingRequirementLine,
                            Map.of("requirement", m)));
                }
                if (missing.isEmpty() && effectFailure.isPresent()) {
                    tip = tip.append(Component.newline())
                        .append(settings.component(player, settings.upgradesMissingRequirementLine,
                            Map.of("requirement", failureText(effectFailure.get()))));
                }
                return tip;
            }
            return desc;
        }
        if (owned) return settings.component(player, settings.upgradesOwnedTooltip, Map.of());
        if (!canAfford) {
            List<String> missing = def.requirements().stream()
                .filter(r -> !r.isMet(player, economy))
                .map(UpgradeRequirement::describe)
                .toList();
            Component tip = Component.empty();
            for (String m : missing) {
                tip = tip.append(settings.component(player, settings.upgradesMissingRequirementLine,
                    Map.of("requirement", m))).append(Component.newline());
            }
            if (missing.isEmpty() && effectFailure.isPresent()) {
                tip = tip.append(settings.component(player, settings.upgradesMissingRequirementLine,
                    Map.of("requirement", failureText(effectFailure.get())))).append(Component.newline());
            }
            return tip;
        }
        Component costs = Component.empty();
        for (UpgradeRequirement req : def.requirements()) {
            costs = costs.append(settings.component(player, settings.upgradesCostLine,
                Map.of("requirement", req.describe()))).append(Component.newline());
        }
        return costs;
    }

    static String formatClaimCost(ClaimUpgradeConfig cfg, MoneyFormatter moneyFormatter,
                                          double cost, int chunks) {
        return switch (cfg.currency()) {
            case "money" -> moneyFormatter.format(cost);
            case "xp" -> (int) Math.ceil(cost) + " XP Levels";
            case "item" -> (cfg.itemAmount() * chunks) + "x "
                + cfg.itemMaterial().name().toLowerCase().replace('_', ' ');
            default -> String.format("%.2f", cost);
        };
    }

    private static Component buildClaimTooltip(ClaimUpgradeConfig cfg, MoneyFormatter moneyFormatter,
                                               int currentLimit, int chunks, double discount) {
        StringBuilder sb = new StringBuilder();
        sb.append("Current limit: ").append(currentLimit)
          .append(" -> New limit: ").append(currentLimit + chunks);
        if (discount > 0) {
            sb.append(String.format(" (%.0f%% discount)", discount * 100));
        }
        double total = ClaimChunkUpgradeService.computeCost(
            cfg.baseCost(), cfg.costMultiplier(), currentLimit, cfg.defaultLimit(), chunks, discount);
        if ("money".equals(cfg.currency())) {
            sb.append("\nTotal: ").append(moneyFormatter.format(total));
        }
        return Component.text(sb.toString());
    }

    static void confirmPurchase(
        Player player, String upgradeId,
        UpgradeRegistry upgradeRegistry,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        Messages messages
    ) {
        confirmPurchase(player, upgradeId, upgradeRegistry, bankService, storageService, null, economy, messages);
    }

    static void confirmPurchase(
        Player player, String upgradeId,
        UpgradeRegistry upgradeRegistry,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenVaultArmoryService armoryService,
        HavenEconomyService economy,
        Messages messages
    ) {
        UpgradeDefinition def = upgradeRegistry.find(upgradeId);
        if (def == null) {
            messages.sendComponent(player, "upgrades.unknown", "&cUnknown upgrade.");
            return;
        }

        if (bankService.purchasedUpgrades(player.getUniqueId()).contains(upgradeId)) {
            messages.sendComponent(player, "upgrades.already-owned", "&cYou already own {upgrade}.",
                Map.of("upgrade", def.displayName()));
            return;
        }

        for (UpgradeRequirement req : def.requirements()) {
            if (!req.isMet(player, economy)) {
                messages.sendComponent(player, "upgrades.requirement-not-met", "&cRequirement not met: {requirement}",
                    Map.of("requirement", String.valueOf(req.describe())));
                return;
            }
        }

        UpgradeContext context = new UpgradeContext(bankService, storageService, armoryService);
        Optional<VaultResult<Void>> validationFailure = firstEffectFailure(def, player.getUniqueId(), context);
        if (validationFailure.isPresent()) {
            sendUpgradeFailure(player, messages, validationFailure.get());
            return;
        }

        List<UpgradeRequirement> consumedRequirements = new ArrayList<>();
        for (UpgradeRequirement req : def.requirements()) {
            VaultResult<Void> consumed = req.consume(player, economy);
            if (!consumed.succeeded()) {
                refundRequirements(consumedRequirements, player, economy);
                messages.sendComponent(player, "upgrades.requirement-not-met",
                    "&cRequirement not met: {requirement}",
                    Map.of("requirement", req.describe()));
                return;
            }
            consumedRequirements.add(req);
        }

        List<UpgradeEffect> appliedEffects = new ArrayList<>();
        for (UpgradeEffect effect : def.effects()) {
            VaultResult<Void> result = effect.apply(player.getUniqueId(), context);
            if (!result.succeeded()) {
                rollbackEffects(appliedEffects, player.getUniqueId(), context);
                refundRequirements(consumedRequirements, player, economy);
                sendUpgradeFailure(player, messages, result);
                return;
            }
            appliedEffects.add(effect);
        }

        VaultResult<?> record = bankService.recordUpgrade(player.getUniqueId(), upgradeId);
        if (record.succeeded()) {
            messages.sendComponent(player, "upgrades.purchase-success", "&aUpgrade purchased: {upgrade}",
                Map.of("upgrade", def.displayName()));
        } else {
            rollbackEffects(appliedEffects, player.getUniqueId(), context);
            refundRequirements(consumedRequirements, player, economy);
            messages.sendComponent(player, "upgrades.record-failed", "&cFailed to record upgrade: {reason}",
                Map.of("reason", failureText(record)));
        }
    }

    private static Optional<VaultResult<Void>> firstEffectFailure(
        UpgradeDefinition def,
        UUID playerId,
        UpgradeContext context
    ) {
        for (UpgradeEffect effect : def.effects()) {
            VaultResult<Void> result = effect.validate(playerId, context);
            if (!result.succeeded()) {
                return Optional.of(result);
            }
        }
        return Optional.empty();
    }

    private static void refundRequirements(
        List<UpgradeRequirement> requirements,
        Player player,
        HavenEconomyService economy
    ) {
        for (int i = requirements.size() - 1; i >= 0; i--) {
            requirements.get(i).refund(player, economy);
        }
    }

    private static void rollbackEffects(
        List<UpgradeEffect> effects,
        UUID playerId,
        UpgradeContext context
    ) {
        for (int i = effects.size() - 1; i >= 0; i--) {
            effects.get(i).rollback(playerId, context);
        }
    }

    private static void sendUpgradeFailure(Player player, Messages messages, VaultResult<?> result) {
        Optional<String> maxSlots = ArmorySlotsEffect.maxSlotsFromFailure(result);
        if (maxSlots.isPresent()) {
            messages.sendComponent(player, "upgrades.max-armory-slots",
                "&cYou already have the maximum armory slots ({max}).",
                Map.of("max", maxSlots.get()));
            return;
        }
        messages.sendComponent(player, "upgrades.apply-failed", "&cUpgrade failed: {reason}",
            Map.of("reason", failureText(result)));
    }

    private static String failureText(VaultResult<?> result) {
        return ArmorySlotsEffect.maxSlotsFromFailure(result)
            .map(max -> "maximum armory slots (" + max + ")")
            .orElseGet(() -> {
                String message = result.message();
                if (message != null && !message.isBlank()) return message;
                return result.failure().map(Enum::name).orElse("unknown error");
            });
    }
}
