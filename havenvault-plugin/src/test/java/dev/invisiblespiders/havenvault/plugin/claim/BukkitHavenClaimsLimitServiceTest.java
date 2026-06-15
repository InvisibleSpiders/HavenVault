package dev.invisiblespiders.havenvault.plugin.claim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.invisiblespiders.havenclaims.api.limit.HavenClaimsLimitService;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.ServicesManager;
import org.junit.jupiter.api.Test;

class BukkitHavenClaimsLimitServiceTest {

    @Test
    void resolvesRegisteredHavenClaimsLimitServiceAndDelegatesCalls() {
        PluginManager pluginManager = mock(PluginManager.class);
        ServicesManager servicesManager = mock(ServicesManager.class);
        Plugin landClaims = mock(Plugin.class);
        HavenClaimsLimitService delegate = mock(HavenClaimsLimitService.class);
        UUID playerId = UUID.randomUUID();

        when(pluginManager.getPlugin("HavenClaims")).thenReturn(landClaims);
        when(landClaims.isEnabled()).thenReturn(true);
        when(servicesManager.load(HavenClaimsLimitService.class)).thenReturn(delegate);
        when(delegate.getLimit(playerId)).thenReturn(12);

        Optional<ClaimLimitService> resolved = BukkitHavenClaimsLimitService.resolve(
            pluginManager, servicesManager, Logger.getLogger("test"));

        assertTrue(resolved.isPresent());
        ClaimLimitService service = resolved.orElseThrow();
        assertEquals(12, service.getLimit(playerId));

        service.setLimit(playerId, 15);
        service.addChunks(playerId, 2);
        service.removeChunks(playerId, 1);

        verify(delegate).setLimit(playerId, 15);
        verify(delegate).addChunks(playerId, 2);
        verify(delegate).removeChunks(playerId, 1);
    }
}
