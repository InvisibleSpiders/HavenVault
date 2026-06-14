package dev.invisiblespiders.havenvault.plugin.claim;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeContext;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ClaimChunkLimitEffectTest {

    @Test
    void delegatesAddChunksToLimitService() {
        ClaimLimitService limitService = mock(ClaimLimitService.class);
        UUID playerId = UUID.randomUUID();
        ClaimChunkLimitEffect effect = new ClaimChunkLimitEffect(limitService, 5);

        effect.apply(playerId, new UpgradeContext(
            mock(HavenVaultBankService.class),
            mock(HavenVaultStorageService.class),
            null
        ));

        verify(limitService).addChunks(playerId, 5);
        verifyNoMoreInteractions(limitService);
    }

    @Test
    void rejectsZeroChunks() {
        ClaimLimitService limitService = mock(ClaimLimitService.class);
        assertThrows(IllegalArgumentException.class,
            () -> new ClaimChunkLimitEffect(limitService, 0));
    }

    @Test
    void rejectsNullLimitService() {
        assertThrows(NullPointerException.class,
            () -> new ClaimChunkLimitEffect(null, 1));
    }
}
