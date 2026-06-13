package dev.invisiblespiders.havenvault.plugin.claim;

import static dev.invisiblespiders.havenvault.plugin.claim.ClaimChunkUpgradeService.computeCost;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class ClaimChunkPricingTest {

    @Test
    void singleChunkAtDefaultLimit() {
        assertEquals(500.0, computeCost(500.0, 1.1, 10, 10, 1, 0.0), 0.001);
    }

    @Test
    void singleChunkOneAboveDefault() {
        assertEquals(550.0, computeCost(500.0, 1.1, 11, 10, 1, 0.0), 0.001);
    }

    @Test
    void fiveChunksBulkWithFivePercentDiscount() {
        assertEquals(2899.92, computeCost(500.0, 1.1, 10, 10, 5, 0.05), 0.1);
    }

    @Test
    void discountAppliedToFullSum() {
        assertEquals(450.0, computeCost(500.0, 1.1, 10, 10, 1, 0.10), 0.001);
    }

    @Test
    void zeroChunksReturnsZero() {
        assertEquals(0.0, computeCost(500.0, 1.1, 10, 10, 0, 0.0), 0.001);
    }
}
