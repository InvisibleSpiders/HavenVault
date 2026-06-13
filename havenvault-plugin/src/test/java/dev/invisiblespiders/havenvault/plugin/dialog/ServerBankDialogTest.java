package dev.invisiblespiders.havenvault.plugin.dialog;

import static org.assertj.core.api.Assertions.assertThat;

import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.bank.MoneyFormatter;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionType;
import dev.invisiblespiders.havenvault.plugin.text.TextFormatter;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ServerBankDialogTest {

    @Test
    void topUpAmountRequiresEnoughBankBalanceToReachGoal() {
        assertThat(ServerBankDialog.topUpAmount(
            new BigDecimal("250.00"),
            Optional.of(new BigDecimal("500.00"))
        )).isEmpty();

        assertThat(ServerBankDialog.topUpAmount(
            new BigDecimal("750.00"),
            Optional.of(new BigDecimal("500.00"))
        )).contains(new BigDecimal("500.00"));
    }

    @Test
    void walletFundedDialogUsesWalletBalanceForPresetAmounts() {
        assertThat(ServerBankDialog.availableDonationBalance(
            ServerBankDialog.FundingSource.WALLET,
            BigDecimal.ZERO,
            new BigDecimal("100.00")
        )).isEqualByComparingTo(new BigDecimal("100.00"));
    }

    @Test
    void bankFundedDialogUsesBankBalanceForPresetAmounts() {
        assertThat(ServerBankDialog.availableDonationBalance(
            ServerBankDialog.FundingSource.BANK,
            new BigDecimal("25.00"),
            new BigDecimal("100.00")
        )).isEqualByComparingTo(new BigDecimal("25.00"));
    }

    @Test
    void selectedFundingSourceUsesCheckboxValueWithFallbackForMissingInput() {
        assertThat(ServerBankDialog.selectedFundingSource(Boolean.TRUE, ServerBankDialog.FundingSource.WALLET))
            .isEqualTo(ServerBankDialog.FundingSource.BANK);
        assertThat(ServerBankDialog.selectedFundingSource(Boolean.FALSE, ServerBankDialog.FundingSource.BANK))
            .isEqualTo(ServerBankDialog.FundingSource.WALLET);
        assertThat(ServerBankDialog.selectedFundingSource(null, ServerBankDialog.FundingSource.BANK))
            .isEqualTo(ServerBankDialog.FundingSource.BANK);
    }

    @Test
    void dialogInputKeysUsePaperSafeNames() {
        assertThat(ServerBankDialog.inputKeys()).allMatch(key -> key.matches("[A-Za-z0-9_]+"));
    }

    @Test
    void presetAmountUsesSelectedSourceAtClickTime() {
        BigDecimal bankBalance = new BigDecimal("25.00");
        BigDecimal walletBalance = new BigDecimal("100.00");

        assertThat(ServerBankDialog.presetAmount(
            ServerBankDialog.DonationPreset.PERCENT,
            50,
            ServerBankDialog.FundingSource.WALLET,
            bankBalance,
            walletBalance,
            Optional.of(new BigDecimal("75.00"))
        )).contains(new BigDecimal("50.00"));

        assertThat(ServerBankDialog.presetAmount(
            ServerBankDialog.DonationPreset.PERCENT,
            50,
            ServerBankDialog.FundingSource.BANK,
            bankBalance,
            walletBalance,
            Optional.of(new BigDecimal("75.00"))
        )).contains(new BigDecimal("12.50"));

        assertThat(ServerBankDialog.presetAmount(
            ServerBankDialog.DonationPreset.ALL,
            0,
            ServerBankDialog.FundingSource.WALLET,
            bankBalance,
            walletBalance,
            Optional.of(new BigDecimal("75.00"))
        )).contains(new BigDecimal("100.00"));

        assertThat(ServerBankDialog.presetAmount(
            ServerBankDialog.DonationPreset.TOP_UP,
            0,
            ServerBankDialog.FundingSource.WALLET,
            bankBalance,
            walletBalance,
            Optional.of(new BigDecimal("75.00"))
        )).contains(new BigDecimal("75.00"));

        assertThat(ServerBankDialog.presetAmount(
            ServerBankDialog.DonationPreset.TOP_UP,
            0,
            ServerBankDialog.FundingSource.BANK,
            bankBalance,
            walletBalance,
            Optional.of(new BigDecimal("75.00"))
        )).isEmpty();
    }

    @Test
    void contributionVarsExposeConfigurableRowPlaceholders() {
        MoneyFormatter moneyFormatter = MoneyFormatter.from(new YamlConfiguration(), null);
        ServerBankTransactionRecord transaction = new ServerBankTransactionRecord(
            42L,
            ServerBankTransactionType.PLAYER_DONATION,
            new BigDecimal("1234.50"),
            new BigDecimal("5000.00"),
            Optional.of(UUID.fromString("00000000-0000-0000-0000-000000000333")),
            Optional.of("SpiderFriend"),
            Optional.empty(),
            Optional.of("bank-transfer"),
            Instant.parse("2026-06-12T22:10:30Z")
        );

        Map<String, String> vars = ServerBankDialog.contributionVars(moneyFormatter, transaction);

        assertThat(vars).containsEntry("transaction_id", "42");
        assertThat(vars).containsEntry("player", "SpiderFriend");
        assertThat(vars).containsEntry("amount", "1,234.50");
        assertThat(vars).containsEntry("amount_raw", "1234.50");
        assertThat(vars).containsEntry("source", "bank");
        assertThat(vars).containsEntry("created_at", "2026-06-12T22:10:30Z");
    }

    @Test
    void contributionHistoryHasSeparateConfigurableDialogText() {
        YamlConfiguration config = new YamlConfiguration();
        GuiSettings.ServerBankDialogSettings settings =
            GuiSettings.from(config, TextFormatter.noop()).serverBankDialog;

        assertThat(settings.historyLabel).isEqualTo("History");
        assertThat(settings.contributionsTitle).isEqualTo("Server Bank History");
    }

    @Test
    void contributionHistoryDialogBuildsItsOwnBodyLines() {
        MoneyFormatter moneyFormatter = MoneyFormatter.from(new YamlConfiguration(), null);
        GuiSettings.ServerBankDialogSettings settings =
            GuiSettings.from(new YamlConfiguration(), TextFormatter.noop()).serverBankDialog;
        ServerBankTransactionRecord transaction = new ServerBankTransactionRecord(
            42L,
            ServerBankTransactionType.PLAYER_DONATION,
            new BigDecimal("1234.50"),
            new BigDecimal("5000.00"),
            Optional.of(UUID.fromString("00000000-0000-0000-0000-000000000333")),
            Optional.of("SpiderFriend"),
            Optional.empty(),
            Optional.of("donation"),
            Instant.parse("2026-06-12T22:10:30Z")
        );

        List<String> lines = ServerBankContributionHistoryDialog.historyLines(
            null,
            moneyFormatter,
            settings,
            VaultResult.success(List.of(transaction))
        ).stream()
            .map(component -> LegacyComponentSerializer.legacySection().serialize(component))
            .toList();

        assertThat(lines).containsExactly(
            "§6Recent Contributions",
            "§7#42 §fSpiderFriend§7 donated §f1,234.50§7 via §fwallet§7 at §f2026-06-12T22:10:30Z"
        );
    }

    @Test
    void contributionHistoryDialogUsesSingleActionNoticeType() {
        assertThat(ServerBankContributionHistoryDialog.usesNoticeDialogType()).isTrue();
    }
}
