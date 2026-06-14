package dev.invisiblespiders.havenvault.plugin.dialog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeDefinition;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeEffect;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeContext;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRequirement;
import dev.invisiblespiders.havenvault.plugin.bank.MoneyFormatter;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimChunkUpgradeService;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimLimitService;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimUpgradeConfig;
import dev.invisiblespiders.havenvault.plugin.claim.PurchaseResult;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import dev.invisiblespiders.havenvault.plugin.text.TextFormatter;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class UpgradesDialogTest {

    private static final UUID PLAYER_ID =
        UUID.fromString("00000000-0000-0000-0000-000000000987");

    @Test
    void purchasableUpgradeOpensConfirmationBeforePurchase() {
        assertThat(UpgradesDialog.actionForUpgrade(false, true))
            .isEqualTo(UpgradesDialog.UpgradeAction.CONFIRM);
        assertThat(UpgradesDialog.actionForUpgrade(true, true))
            .isEqualTo(UpgradesDialog.UpgradeAction.DISABLED);
        assertThat(UpgradesDialog.actionForUpgrade(false, false))
            .isEqualTo(UpgradesDialog.UpgradeAction.EXPLAIN_LOCKED);
    }

    @Test
    void upgradeActionLocksWhenEffectValidationFails() {
        assertThat(UpgradesDialog.actionForUpgrade(false, true, false))
            .isEqualTo(UpgradesDialog.UpgradeAction.EXPLAIN_LOCKED);
    }

    @Test
    void claimUpgradeMoneyCostUsesNumericFormatterWithoutEconomyCurrencySuffix() {
        HavenEconomyService economy = mock(HavenEconomyService.class);
        when(economy.format(500.0)).thenReturn("500.00 vault");
        ClaimUpgradeConfig config = new ClaimUpgradeConfig(
            true, 500.0, 1.1, 10, "money", Material.DIAMOND, 1, List.of());
        MoneyFormatter formatter = MoneyFormatter.from(new YamlConfiguration(), economy);

        String label = UpgradesDialog.formatClaimCost(config, formatter, 500.0, 1);

        assertThat(label).isEqualTo("500.00");
    }

    @Test
    void claimUpgradeButtonIsLockedWhenPlayerCannotAffordCost() {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(PLAYER_ID);
        HavenEconomyService economy = mock(HavenEconomyService.class);
        when(economy.isMoneyAvailable()).thenReturn(true);
        when(economy.has(PLAYER_ID, 500.0)).thenReturn(false);
        ClaimLimitService limitService = mock(ClaimLimitService.class);
        when(limitService.getLimit(PLAYER_ID)).thenReturn(10);
        ClaimChunkUpgradeService service = new ClaimChunkUpgradeService(
            new ClaimUpgradeConfig(true, 500.0, 1.1, 10, "money", Material.DIAMOND, 1, List.of()),
            limitService,
            Logger.getLogger("test")
        );

        assertThat(UpgradesDialog.actionForClaimUpgrade(player, economy, service, 1, 0.0))
            .isEqualTo(UpgradesDialog.UpgradeAction.EXPLAIN_LOCKED);
    }

    @Test
    void claimUpgradePurchaseResultUsesConfigurableMessages() {
        Player player = mock(Player.class);
        YamlConfiguration config = new YamlConfiguration();
        config.set("upgrades.claim-purchase-success", "Bought {chunks}; now {limit}; cost {cost}");
        config.set("upgrades.claim-purchase-failed", "No chunks: {reason}");
        Messages messages = new Messages(() -> config, TextFormatter.noop());

        UpgradesDialog.sendClaimPurchaseResult(player, messages, 5, PurchaseResult.success(15, 500.0));
        UpgradesDialog.sendClaimPurchaseResult(player, messages, 5, PurchaseResult.failure("too pricey"));

        verify(player).sendMessage(Component.text("Bought 5; now 15; cost 500.00"));
        verify(player).sendMessage(Component.text("No chunks: too pricey"));
    }

    @Test
    void confirmedPurchaseRechecksRequirementsBeforeConsuming() {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(PLAYER_ID);
        HavenEconomyService economy = mock(HavenEconomyService.class);
        HavenVaultBankService bankService = mock(HavenVaultBankService.class);
        HavenVaultStorageService storageService = mock(HavenVaultStorageService.class);
        HavenVaultArmoryService armoryService = mock(HavenVaultArmoryService.class);
        UpgradeRegistry registry = mock(UpgradeRegistry.class);
        UpgradeRequirement requirement = mock(UpgradeRequirement.class);
        when(requirement.isMet(player, economy)).thenReturn(false);
        UpgradeEffect effect = mock(UpgradeEffect.class);
        UpgradeDefinition upgrade = new UpgradeDefinition(
            "bank-cap-1",
            "Bank Cap I",
            "More room",
            List.of(requirement),
            List.of(effect)
        );
        when(registry.find("bank-cap-1")).thenReturn(upgrade);
        when(bankService.purchasedUpgrades(PLAYER_ID)).thenReturn(List.of());

        UpgradesDialog.confirmPurchase(
            player, "bank-cap-1", registry, bankService, storageService, armoryService, economy, messages()
        );

        verify(requirement, never()).consume(player, economy);
        verify(effect, never()).apply(org.mockito.ArgumentMatchers.eq(PLAYER_ID),
            org.mockito.ArgumentMatchers.any(UpgradeContext.class));
        verify(bankService, never()).recordUpgrade(PLAYER_ID, "bank-cap-1");
    }

    @Test
    void confirmedPurchaseDoesNotConsumeWhenEffectValidationFails() {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(PLAYER_ID);
        HavenEconomyService economy = mock(HavenEconomyService.class);
        HavenVaultBankService bankService = mock(HavenVaultBankService.class);
        HavenVaultStorageService storageService = mock(HavenVaultStorageService.class);
        HavenVaultArmoryService armoryService = mock(HavenVaultArmoryService.class);
        UpgradeRegistry registry = mock(UpgradeRegistry.class);
        UpgradeRequirement requirement = mock(UpgradeRequirement.class);
        when(requirement.isMet(player, economy)).thenReturn(true);
        when(requirement.consume(player, economy)).thenReturn(VaultResult.success());
        UpgradeEffect effect = mock(UpgradeEffect.class);
        when(effect.validate(org.mockito.ArgumentMatchers.eq(PLAYER_ID),
            org.mockito.ArgumentMatchers.any(UpgradeContext.class)))
            .thenReturn(VaultResult.failure(VaultFailure.SLOT_FULL, "Maximum armory slots reached."));
        UpgradeDefinition upgrade = new UpgradeDefinition(
            "armory-slot-2",
            "Armory Slot II",
            "More gear",
            List.of(requirement),
            List.of(effect)
        );
        when(registry.find("armory-slot-2")).thenReturn(upgrade);
        when(bankService.purchasedUpgrades(PLAYER_ID)).thenReturn(List.of());

        UpgradesDialog.confirmPurchase(
            player, "armory-slot-2", registry, bankService, storageService, armoryService, economy, messages()
        );

        verify(requirement, never()).consume(player, economy);
        verify(effect, never()).apply(org.mockito.ArgumentMatchers.eq(PLAYER_ID),
            org.mockito.ArgumentMatchers.any(UpgradeContext.class));
        verify(bankService, never()).recordUpgrade(PLAYER_ID, "armory-slot-2");
    }

    @Test
    void confirmedPurchaseRefundsRequirementsAndRollsBackAppliedEffectsWhenLaterEffectFails() {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(PLAYER_ID);
        HavenEconomyService economy = mock(HavenEconomyService.class);
        HavenVaultBankService bankService = mock(HavenVaultBankService.class);
        HavenVaultStorageService storageService = mock(HavenVaultStorageService.class);
        HavenVaultArmoryService armoryService = mock(HavenVaultArmoryService.class);
        UpgradeRegistry registry = mock(UpgradeRegistry.class);
        TrackingRequirement requirement = new TrackingRequirement();
        TrackingEffect appliedEffect = new TrackingEffect(VaultResult.success());
        TrackingEffect failingEffect = new TrackingEffect(
            VaultResult.failure(VaultFailure.STORAGE_ERROR, "effect failed"));
        UpgradeDefinition upgrade = new UpgradeDefinition(
            "armory-slot-2",
            "Armory Slot II",
            "More gear",
            List.of(requirement),
            List.of(appliedEffect, failingEffect)
        );
        when(registry.find("armory-slot-2")).thenReturn(upgrade);
        when(bankService.purchasedUpgrades(PLAYER_ID)).thenReturn(List.of());

        UpgradesDialog.confirmPurchase(
            player, "armory-slot-2", registry, bankService, storageService, armoryService, economy, messages()
        );

        assertThat(requirement.consumed).isTrue();
        assertThat(requirement.refunded).isTrue();
        assertThat(appliedEffect.applied).isTrue();
        assertThat(appliedEffect.rolledBack).isTrue();
        verify(bankService, never()).recordUpgrade(PLAYER_ID, "armory-slot-2");
    }

    @Test
    void confirmedPurchaseRefundsRequirementsAndRollsBackAppliedEffectsWhenRecordFails() {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(PLAYER_ID);
        HavenEconomyService economy = mock(HavenEconomyService.class);
        HavenVaultBankService bankService = mock(HavenVaultBankService.class);
        HavenVaultStorageService storageService = mock(HavenVaultStorageService.class);
        HavenVaultArmoryService armoryService = mock(HavenVaultArmoryService.class);
        UpgradeRegistry registry = mock(UpgradeRegistry.class);
        TrackingRequirement requirement = new TrackingRequirement();
        TrackingEffect appliedEffect = new TrackingEffect(VaultResult.success());
        UpgradeDefinition upgrade = new UpgradeDefinition(
            "armory-slot-2",
            "Armory Slot II",
            "More gear",
            List.of(requirement),
            List.of(appliedEffect)
        );
        when(registry.find("armory-slot-2")).thenReturn(upgrade);
        when(bankService.purchasedUpgrades(PLAYER_ID)).thenReturn(List.of());
        when(bankService.recordUpgrade(PLAYER_ID, "armory-slot-2"))
            .thenReturn(VaultResult.failure(VaultFailure.STORAGE_ERROR, "record failed"));

        UpgradesDialog.confirmPurchase(
            player, "armory-slot-2", registry, bankService, storageService, armoryService, economy, messages()
        );

        assertThat(requirement.consumed).isTrue();
        assertThat(requirement.refunded).isTrue();
        assertThat(appliedEffect.applied).isTrue();
        assertThat(appliedEffect.rolledBack).isTrue();
        verify(bankService).recordUpgrade(PLAYER_ID, "armory-slot-2");
    }

    @Test
    void confirmedPurchaseConsumesAndRecordsUpgrade() {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(PLAYER_ID);
        HavenEconomyService economy = mock(HavenEconomyService.class);
        HavenVaultBankService bankService = mock(HavenVaultBankService.class);
        HavenVaultStorageService storageService = mock(HavenVaultStorageService.class);
        HavenVaultArmoryService armoryService = mock(HavenVaultArmoryService.class);
        UpgradeRegistry registry = mock(UpgradeRegistry.class);
        UpgradeRequirement requirement = mock(UpgradeRequirement.class);
        when(requirement.isMet(player, economy)).thenReturn(true);
        when(requirement.consume(player, economy)).thenReturn(VaultResult.success());
        UpgradeEffect effect = mock(UpgradeEffect.class);
        when(effect.validate(org.mockito.ArgumentMatchers.eq(PLAYER_ID),
            org.mockito.ArgumentMatchers.any(UpgradeContext.class))).thenReturn(VaultResult.success());
        when(effect.apply(org.mockito.ArgumentMatchers.eq(PLAYER_ID),
            org.mockito.ArgumentMatchers.any(UpgradeContext.class))).thenReturn(VaultResult.success());
        UpgradeDefinition upgrade = new UpgradeDefinition(
            "bank-cap-1",
            "Bank Cap I",
            "More room",
            List.of(requirement),
            List.of(effect)
        );
        when(registry.find("bank-cap-1")).thenReturn(upgrade);
        when(bankService.purchasedUpgrades(PLAYER_ID)).thenReturn(List.of());
        when(bankService.recordUpgrade(PLAYER_ID, "bank-cap-1"))
            .thenReturn(VaultResult.success(mock(BankAccountView.class)));

        UpgradesDialog.confirmPurchase(
            player, "bank-cap-1", registry, bankService, storageService, armoryService, economy, messages()
        );

        verify(requirement).consume(player, economy);
        verify(effect).apply(org.mockito.ArgumentMatchers.eq(PLAYER_ID),
            org.mockito.ArgumentMatchers.any(UpgradeContext.class));
        verify(bankService).recordUpgrade(PLAYER_ID, "bank-cap-1");
    }

    @Test
    void upgradeConfirmationTextIsConfigurable() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("gui.dialogs.bank.upgrades-confirm-title", "&6Buy {upgrade}?");
        config.set("gui.dialogs.bank.upgrades-confirm-body", List.of(
            "&7Description: &f{description}",
            "&7Cost:",
            "{requirements}"
        ));
        config.set("gui.dialogs.bank.upgrades-confirm-button", "&aBuy it");
        config.set("gui.dialogs.bank.upgrades-cancel-button", "&cNevermind");

        GuiSettings.BankDialogSettings settings =
            GuiSettings.from(config, TextFormatter.noop()).bankDialog;

        assertThat(settings.upgradesConfirmTitle).isEqualTo("&6Buy {upgrade}?");
        assertThat(settings.upgradesConfirmBody).containsExactly(
            "&7Description: &f{description}",
            "&7Cost:",
            "{requirements}"
        );
        assertThat(settings.upgradesConfirmButton).isEqualTo("&aBuy it");
        assertThat(settings.upgradesCancelButton).isEqualTo("&cNevermind");
    }

    private static Messages messages() {
        return new Messages(YamlConfiguration::new, TextFormatter.noop());
    }

    private static final class TrackingRequirement implements UpgradeRequirement {
        private boolean consumed;
        private boolean refunded;

        @Override
        public boolean isMet(Player player, HavenEconomyService economy) {
            return true;
        }

        @Override
        public VaultResult<Void> consume(Player player, HavenEconomyService economy) {
            consumed = true;
            return VaultResult.success();
        }

        @Override
        public VaultResult<Void> refund(Player player, HavenEconomyService economy) {
            refunded = true;
            return VaultResult.success();
        }

        @Override
        public String describe() {
            return "tracking";
        }
    }

    private static final class TrackingEffect implements UpgradeEffect {
        private final VaultResult<Void> applyResult;
        private boolean applied;
        private boolean rolledBack;

        private TrackingEffect(VaultResult<Void> applyResult) {
            this.applyResult = applyResult;
        }

        @Override
        public VaultResult<Void> apply(UUID playerId, UpgradeContext context) {
            applied = true;
            return applyResult;
        }

        @Override
        public VaultResult<Void> rollback(UUID playerId, UpgradeContext context) {
            rolledBack = true;
            return VaultResult.success();
        }
    }
}
