package dev.invisiblespiders.havenvault.plugin.menu;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

class StorageMenuListenerTest {

    @Test
    void freeInventorySpaceCountsMatchingPartialStacksAndEmptySlots() {
        ItemStack prototype = stack(64, 1);
        ItemStack partialMatch = stack(64, 24);
        when(partialMatch.isSimilar(prototype)).thenReturn(true);
        ItemStack differentItem = stack(64, 3);
        when(differentItem.isSimilar(prototype)).thenReturn(false);

        long free = StorageMenuListener.countFreeInventorySpace(
            new ItemStack[] {partialMatch, differentItem, null},
            prototype,
            128
        );

        assertThat(free).isEqualTo(104);
    }

    @Test
    void freeInventorySpaceCapsAtRequestedAmount() {
        ItemStack prototype = stack(16, 1);

        long free = StorageMenuListener.countFreeInventorySpace(
            new ItemStack[] {null, null, null},
            prototype,
            20
        );

        assertThat(free).isEqualTo(20);
    }

    private static ItemStack stack(int maxStackSize, int amount) {
        ItemStack stack = mock(ItemStack.class);
        when(stack.getMaxStackSize()).thenReturn(maxStackSize);
        when(stack.getAmount()).thenReturn(amount);
        return stack;
    }
}
