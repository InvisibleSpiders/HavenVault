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
}
