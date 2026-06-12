package dev.invisiblespiders.havenvault.plugin.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ServerBankCommandTest {
    @Test
    void parseAmountAcceptsPositiveDecimals() {
        Optional<BigDecimal> amount = ServerBankCommand.parsePositiveAmount("12.34");

        assertThat(amount).contains(new BigDecimal("12.34"));
    }

    @Test
    void parseAmountRejectsZeroNegativeAndInvalidText() {
        assertThat(ServerBankCommand.parsePositiveAmount("0")).isEmpty();
        assertThat(ServerBankCommand.parsePositiveAmount("-1")).isEmpty();
        assertThat(ServerBankCommand.parsePositiveAmount("nope")).isEmpty();
    }

    @Test
    void parseAmountRejectsAmountsThatNormalizeToZero() {
        assertThat(ServerBankCommand.parsePositiveAmount("0.004")).isEmpty();
    }

    @Test
    void parseAmountNormalizesToTwoDecimalsHalfUp() {
        Optional<BigDecimal> amount = ServerBankCommand.parsePositiveAmount("10.005");

        assertThat(amount).contains(new BigDecimal("10.01"));
    }

    @Test
    void joinReasonPreservesWordsAfterStartIndex() {
        String reason = ServerBankCommand.joinReason(
            new String[] {"admin", "serverbank", "add", "100", "opening", "funds"},
            4
        );

        assertThat(reason).isEqualTo("opening funds");
    }
}
