package dev.invisiblespiders.havenvault.api.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VaultApiModelTest {
    @Test
    void capacitySupportsUnlimitedAndLimitedViews() {
        assertThat(Capacity.unlimited().isUnlimited()).isTrue();

        Capacity limited = Capacity.limited(100);

        assertThat(limited.isUnlimited()).isFalse();
        assertThat(limited.limit()).hasValue(100);
    }

    @Test
    void capacityRejectsNegativeLimits() {
        assertThatThrownBy(() -> Capacity.limited(-1))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("non-negative");
    }

    @Test
    void vaultResultModelsSuccessAndFailure() {
        VaultResult<String> success = VaultResult.success("ok");

        assertThat(success.succeeded()).isTrue();
        assertThat(success.value()).hasValue("ok");
        assertThat(success.failure()).isEmpty();
        assertThat(success.message()).isEmpty();

        VaultResult<String> failure = VaultResult.failure(VaultFailure.BLACKLISTED_ITEM, "Blocked item.");

        assertThat(failure.succeeded()).isFalse();
        assertThat(failure.value()).isEmpty();
        assertThat(failure.failure()).hasValue(VaultFailure.BLACKLISTED_ITEM);
        assertThat(failure.message()).isEqualTo("Blocked item.");
    }

    @Test
    void bankAccountViewCarriesDecimalAndDateValues() {
        UUID playerId = UUID.randomUUID();
        LocalDate lastAccrualDate = LocalDate.of(2026, 6, 10);

        BankAccountView account = new BankAccountView(
            playerId,
            new BigDecimal("125.50"),
            new BigDecimal("1000.00"),
            new BigDecimal("0.025"),
            7,
            lastAccrualDate
        );

        assertThat(account.playerId()).isEqualTo(playerId);
        assertThat(account.balance()).isEqualByComparingTo("125.50");
        assertThat(account.balanceCap()).isEqualByComparingTo("1000.00");
        assertThat(account.currentInterestRate()).isEqualByComparingTo("0.025");
        assertThat(account.streakDays()).isEqualTo(7);
        assertThat(account.lastAccrualDate()).isEqualTo(lastAccrualDate);
    }
}
