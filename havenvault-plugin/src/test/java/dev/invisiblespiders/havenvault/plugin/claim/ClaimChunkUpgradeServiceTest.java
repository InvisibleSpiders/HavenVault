package dev.invisiblespiders.havenvault.plugin.claim;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class ClaimChunkUpgradeServiceTest {

    private final ClaimLimitService limitService = mock(ClaimLimitService.class);
    private final HavenEconomyService economy = mock(HavenEconomyService.class);
    private final Player player = mock(Player.class);
    private final UUID playerId = UUID.randomUUID();

    private ClaimChunkUpgradeService service(boolean withHavenClaims) {
        ClaimUpgradeConfig config = new ClaimUpgradeConfig(
            true, 500.0, 1.1, 10, "money", Material.DIAMOND, 1,
            List.of(new ClaimUpgradeConfig.BulkOption(1, 0.0))
        );
        return new ClaimChunkUpgradeService(
            config, withHavenClaims ? limitService : null, Logger.getLogger("test"));
    }

    @Test
    void isAvailableFalseWhenHavenClaimsAbsent() {
        assertFalse(service(false).isAvailable());
    }

    @Test
    void isAvailableTrueWhenHavenClaimsPresent() {
        assertTrue(service(true).isAvailable());
    }

    @Test
    void reloadUpdatesClaimUpgradeConfigWithoutRestart() {
        ClaimChunkUpgradeService service = service(true);
        ClaimUpgradeConfig newConfig = new ClaimUpgradeConfig(
            true, 750.0, 1.25, 12, "xp", Material.EMERALD, 3,
            List.of(new ClaimUpgradeConfig.BulkOption(5, 0.2))
        );

        service.reload(newConfig);

        assertEquals("xp", service.config().currency());
        assertEquals(750.0, service.config().baseCost(), 0.001);
        assertEquals(5, service.config().bulkOptions().getFirst().chunks());
    }

    @Test
    void purchaseFailsGracefullyWhenUnavailable() {
        PurchaseResult result = service(false).purchase(player, economy, 1, 0.0);
        assertFalse(result.success());
        assertNotNull(result.message());
        verifyNoInteractions(limitService, economy);
    }

    @Test
    void purchasesChunkAndDeductsMoneyOnSuccess() {
        when(player.getUniqueId()).thenReturn(playerId);
        when(limitService.getLimit(playerId)).thenReturn(10, 11);
        when(economy.isMoneyAvailable()).thenReturn(true);
        when(economy.has(eq(playerId), anyDouble())).thenReturn(true);
        when(economy.withdraw(eq(playerId), anyDouble())).thenReturn(true);

        PurchaseResult result = service(true).purchase(player, economy, 1, 0.0);

        assertTrue(result.success());
        assertEquals(11, result.newLimit());
        assertEquals(500.0, result.cost(), 0.001);
        verify(economy).withdraw(eq(playerId), eq(500.0));
        verify(limitService).addChunks(playerId, 1);
    }

    @Test
    void rejectsWhenInsufficientFunds() {
        when(player.getUniqueId()).thenReturn(playerId);
        when(limitService.getLimit(playerId)).thenReturn(10);
        when(economy.isMoneyAvailable()).thenReturn(true);
        when(economy.has(eq(playerId), anyDouble())).thenReturn(false);

        PurchaseResult result = service(true).purchase(player, economy, 1, 0.0);

        assertFalse(result.success());
        verify(economy, never()).withdraw(any(), anyDouble());
        verify(limitService, never()).addChunks(any(), anyInt());
    }

    @Test
    void rejectsWhenMoneyWithdrawFails() {
        when(player.getUniqueId()).thenReturn(playerId);
        when(limitService.getLimit(playerId)).thenReturn(10);
        when(economy.isMoneyAvailable()).thenReturn(true);
        when(economy.has(eq(playerId), anyDouble())).thenReturn(true);
        when(economy.withdraw(eq(playerId), anyDouble())).thenReturn(false);

        PurchaseResult result = service(true).purchase(player, economy, 1, 0.0);

        assertFalse(result.success());
        assertNotNull(result.message());
        verify(economy).withdraw(eq(playerId), eq(500.0));
        verify(limitService, never()).addChunks(any(), anyInt());
    }

    @Test
    void refundsMoneyWhenAddChunksFails() {
        when(player.getUniqueId()).thenReturn(playerId);
        when(limitService.getLimit(playerId)).thenReturn(10);
        when(economy.isMoneyAvailable()).thenReturn(true);
        when(economy.has(eq(playerId), anyDouble())).thenReturn(true);
        when(economy.withdraw(eq(playerId), anyDouble())).thenReturn(true);
        doThrow(new RuntimeException("DB error")).when(limitService).addChunks(any(), anyInt());

        PurchaseResult result = service(true).purchase(player, economy, 1, 0.0);

        assertFalse(result.success());
        verify(economy).withdraw(eq(playerId), anyDouble());
        verify(economy).deposit(eq(playerId), anyDouble());
    }
}
