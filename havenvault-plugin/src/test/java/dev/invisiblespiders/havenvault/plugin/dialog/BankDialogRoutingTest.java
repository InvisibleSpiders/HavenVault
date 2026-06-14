package dev.invisiblespiders.havenvault.plugin.dialog;

import static org.assertj.core.api.Assertions.assertThatNoException;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.MoneyFormatter;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimChunkUpgradeService;
import dev.invisiblespiders.havenvault.plugin.command.UpgradesCommand;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.service.ServerBankService;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import java.util.function.Supplier;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class BankDialogRoutingTest {

    @Test
    void moneyTransferDialogsCanCarryServerBankContextBackToBankDialog() {
        assertThatNoException().isThrownBy(() -> BankDepositDialog.class.getMethod(
            "show",
            Player.class,
            HavenVaultBankService.class,
            HavenVaultStorageService.class,
            HavenEconomyService.class,
            MoneyFormatter.class,
            UpgradeRegistry.class,
            ServerBankService.class,
            GuiSettings.BankDialogSettings.class,
            GuiSettings.ServerBankDialogSettings.class,
            Messages.class
        ));
        assertThatNoException().isThrownBy(() -> BankWithdrawDialog.class.getMethod(
            "show",
            Player.class,
            HavenVaultBankService.class,
            HavenVaultStorageService.class,
            HavenEconomyService.class,
            MoneyFormatter.class,
            UpgradeRegistry.class,
            ServerBankService.class,
            GuiSettings.BankDialogSettings.class,
            GuiSettings.ServerBankDialogSettings.class,
            Messages.class
        ));
    }

    @Test
    void upgradesCommandCanCarryServerBankAndArmoryContextBackToBankDialog() {
        assertThatNoException().isThrownBy(() -> UpgradesCommand.class.getConstructor(
            HavenVaultBankService.class,
            HavenVaultStorageService.class,
            HavenVaultArmoryService.class,
            HavenEconomyService.class,
            MoneyFormatter.class,
            Supplier.class,
            ServerBankService.class,
            Supplier.class,
            Supplier.class,
            Messages.class,
            ClaimChunkUpgradeService.class
        ));
    }
}
