package dev.invisiblespiders.havenvault.plugin.dialog;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Optional;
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
}
