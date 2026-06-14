package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.invisiblespiders.havenvault.api.model.ArmorySetView;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ArmorySlotsEffectTest {

    private static final UUID PLAYER_ID =
        UUID.fromString("00000000-0000-0000-0000-000000000333");

    @Test
    void appliesArmorySlotsWhenUnderMax() {
        HavenVaultArmoryService armoryService = mock(HavenVaultArmoryService.class);
        when(armoryService.sets(PLAYER_ID)).thenReturn(List.of(slot(0)));
        when(armoryService.addSlots(PLAYER_ID, 1)).thenReturn(VaultResult.success());
        ArmorySlotsEffect effect = new ArmorySlotsEffect(1, 3);

        VaultResult<Void> validate = effect.validate(PLAYER_ID, context(armoryService));
        VaultResult<Void> applied = effect.apply(PLAYER_ID, context(armoryService));

        assertThat(validate.succeeded()).isTrue();
        assertThat(applied.succeeded()).isTrue();
        verify(armoryService).addSlots(PLAYER_ID, 1);
    }

    @Test
    void rejectsArmorySlotsBeyondMax() {
        HavenVaultArmoryService armoryService = mock(HavenVaultArmoryService.class);
        when(armoryService.sets(PLAYER_ID)).thenReturn(List.of(slot(0), slot(1), slot(2)));
        ArmorySlotsEffect effect = new ArmorySlotsEffect(1, 3);

        VaultResult<Void> result = effect.validate(PLAYER_ID, context(armoryService));

        assertThat(result.succeeded()).isFalse();
        assertThat(result.failure()).contains(VaultFailure.SLOT_FULL);
        assertThat(ArmorySlotsEffect.maxSlotsFromFailure(result)).contains("3");
        verify(armoryService, never()).addSlots(PLAYER_ID, 1);
    }

    @Test
    void rollbackRemovesGrantedArmorySlots() {
        HavenVaultArmoryService armoryService = mock(HavenVaultArmoryService.class);
        when(armoryService.removeSlots(PLAYER_ID, 1, false)).thenReturn(VaultResult.success());
        ArmorySlotsEffect effect = new ArmorySlotsEffect(1, 3);

        VaultResult<Void> result = effect.rollback(PLAYER_ID, context(armoryService));

        assertThat(result.succeeded()).isTrue();
        verify(armoryService).removeSlots(PLAYER_ID, 1, false);
    }

    private static UpgradeContext context(HavenVaultArmoryService armoryService) {
        return new UpgradeContext(
            mock(HavenVaultBankService.class),
            mock(HavenVaultStorageService.class),
            armoryService
        );
    }

    private static ArmorySetView slot(int index) {
        return new ArmorySetView(PLAYER_ID, index, "", false);
    }
}
