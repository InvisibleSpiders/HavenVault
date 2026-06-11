package dev.invisiblespiders.havenvault.plugin.service;

import static org.assertj.core.api.Assertions.assertThat;

import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.model.Capacity;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import java.math.BigDecimal;
import java.util.UUID;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

class ServiceDefaultsTest {
    private static final UUID PLAYER_ID = UUID.fromString("2ec3d32f-65c7-478c-9aa2-ec3d31c60459");

    @Test
    void storageServiceWithoutRepositoryReturnsEmptySlotsAndPersistenceFailures() {
        StorageServiceImpl service = new StorageServiceImpl();

        assertThat(service.slots(PLAYER_ID)).isEmpty();
        assertStorageFailure(service.setSlotCount(PLAYER_ID, 3));
        assertStorageFailure(service.addSlots(PLAYER_ID, 1));
        assertStorageFailure(service.removeSlots(PLAYER_ID, 1, false));
        assertStorageFailure(service.setSlotCapacity(PLAYER_ID, 0, Capacity.limited(64)));
    }

    @Test
    void bankServiceReturnsDefaultAccountAndEconomyFailures() {
        BankServiceImpl service = new BankServiceImpl();

        BankAccountView account = service.account(PLAYER_ID);

        assertThat(account.playerId()).isEqualTo(PLAYER_ID);
        assertThat(account.balance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(account.balanceCap()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(account.currentInterestRate()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(account.streakDays()).isZero();
        assertThat(account.lastAccrualDate()).isEmpty();

        assertPersistenceFailure(service.deposit(PLAYER_ID, BigDecimal.ONE));
        assertPersistenceFailure(service.withdraw(PLAYER_ID, BigDecimal.ONE));
        assertPersistenceFailure(service.accrueForLogin(PLAYER_ID));
        assertPersistenceFailure(service.recordUpgrade(PLAYER_ID, "test-upgrade"));
        assertPersistenceFailure(service.setBalanceCap(PLAYER_ID, BigDecimal.ONE));
        assertPersistenceFailure(service.increaseBankCap(PLAYER_ID, BigDecimal.ONE));
        assertThat(service.purchasedUpgrades(PLAYER_ID)).isEmpty();
    }

    @Test
    void armoryServiceReturnsEmptySetsAndPersistenceFailures() {
        ArmoryServiceImpl service = new ArmoryServiceImpl();

        assertThat(service.sets(PLAYER_ID)).isEmpty();
        assertArmoryFailure(service.setSlotCount(PLAYER_ID, 3));
        assertArmoryFailure(service.addSlots(PLAYER_ID, 1));
        assertArmoryFailure(service.removeSlots(PLAYER_ID, 1, false));
        assertArmoryFailure(service.rename(PLAYER_ID, 0, "Default"));
        assertArmoryFailure(service.saveSet(PLAYER_ID, 0, "", new ItemStack[0]));
        assertArmoryFailure(service.loadEquipment(PLAYER_ID, 0));
        assertArmoryFailure(service.clearSet(PLAYER_ID, 0));
    }

    private static void assertStorageFailure(VaultResult<Void> result) {
        assertThat(result.succeeded()).isFalse();
        assertThat(result.failure()).contains(VaultFailure.STORAGE_ERROR);
        assertThat(result.message()).contains("Storage persistence is not initialized");
    }

    private static void assertEconomyFailure(VaultResult<BankAccountView> result) {
        assertThat(result.succeeded()).isFalse();
        assertThat(result.failure()).contains(VaultFailure.ECONOMY_UNAVAILABLE);
        assertThat(result.message()).contains("HavenCore economy is not initialized");
    }

    private static void assertPersistenceFailure(VaultResult<BankAccountView> result) {
        assertThat(result.succeeded()).isFalse();
        assertThat(result.failure()).contains(VaultFailure.STORAGE_ERROR);
        assertThat(result.message()).contains("Bank persistence is not initialized");
    }

    private static void assertArmoryFailure(VaultResult<?> result) {
        assertThat(result.succeeded()).isFalse();
        assertThat(result.failure()).contains(VaultFailure.STORAGE_ERROR);
        assertThat(result.message()).contains("Armory persistence is not initialized");
    }
}
