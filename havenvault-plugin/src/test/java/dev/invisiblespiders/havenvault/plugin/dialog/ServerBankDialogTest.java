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
}
