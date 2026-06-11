package dev.invisiblespiders.havenvault.api.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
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
    void vaultResultRejectsNullTypedSuccessAndSupportsVoidSuccess() {
        assertThatThrownBy(() -> VaultResult.success((String) null))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("value");

        VaultResult<Void> success = VaultResult.success();

        assertThat(success.succeeded()).isTrue();
        assertThat(success.value()).isEmpty();
        assertThat(success.failure()).isEmpty();
    }

    @Test
    void storageSlotViewRequiresExplicitFingerprintOptional() {
        UUID playerId = UUID.randomUUID();

        StorageSlotView empty = new StorageSlotView(
            playerId,
            0,
            Optional.empty(),
            0,
            Capacity.limited(100),
            Optional.empty()
        );

        assertThat(empty.itemFingerprint()).isEmpty();
        assertThatThrownBy(() -> new StorageSlotView(
            playerId,
            0,
            null,
            0,
            Capacity.limited(100),
            Optional.empty()
        ))
            .isInstanceOf(NullPointerException.class)
            .hasMessageContaining("itemFingerprint");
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
            Optional.of(lastAccrualDate)
        );

        assertThat(account.playerId()).isEqualTo(playerId);
        assertThat(account.balance()).isEqualByComparingTo("125.50");
        assertThat(account.balanceCap()).isEqualByComparingTo("1000.00");
        assertThat(account.currentInterestRate()).isEqualByComparingTo("0.025");
        assertThat(account.streakDays()).isEqualTo(7);
        assertThat(account.lastAccrualDate()).contains(lastAccrualDate);
    }

    @Test
    void bankAccountViewCanRepresentNeverAccrued() {
        BankAccountView account = new BankAccountView(
            UUID.randomUUID(),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            0,
            Optional.empty()
        );

        assertThat(account.lastAccrualDate()).isEmpty();
    }
}
