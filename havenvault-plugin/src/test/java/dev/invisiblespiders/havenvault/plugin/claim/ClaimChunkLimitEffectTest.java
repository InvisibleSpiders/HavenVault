package dev.invisiblespiders.havenvault.plugin.claim;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.nick.landclaims.api.limit.LandClaimsLimitService;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ClaimChunkLimitEffectTest {

    @Test
    void delegatesAddChunksToLimitService() {
        LandClaimsLimitService limitService = mock(LandClaimsLimitService.class);
        UUID playerId = UUID.randomUUID();
        ClaimChunkLimitEffect effect = new ClaimChunkLimitEffect(limitService, 5);

        effect.apply(playerId, null, null);

        verify(limitService).addChunks(playerId, 5);
        verifyNoMoreInteractions(limitService);
    }

    @Test
    void rejectsZeroChunks() {
        LandClaimsLimitService limitService = mock(LandClaimsLimitService.class);
        assertThrows(IllegalArgumentException.class,
            () -> new ClaimChunkLimitEffect(limitService, 0));
    }

    @Test
    void rejectsNullLimitService() {
        assertThrows(NullPointerException.class,
            () -> new ClaimChunkLimitEffect(null, 1));
    }
}
