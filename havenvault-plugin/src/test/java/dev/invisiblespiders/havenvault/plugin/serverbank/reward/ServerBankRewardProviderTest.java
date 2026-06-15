package dev.invisiblespiders.havenvault.plugin.serverbank.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.invisiblespiders.haven.api.reward.RewardClaimResult;
import dev.invisiblespiders.haven.api.reward.RewardHandler;
import dev.invisiblespiders.haven.api.reward.RewardRecord;
import dev.invisiblespiders.haven.api.reward.RewardStatus;
import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class ServerBankRewardProviderTest {
    private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-000000000404");

    @Test
    void moneyRewardPaysPlayerWallet() {
        HavenEconomyService economy = mock(HavenEconomyService.class);
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(PLAYER_ID);
        when(economy.isMoneyAvailable()).thenReturn(true);
        when(economy.deposit(PLAYER_ID, 25.50)).thenReturn(true);
        ServerBankRewardProvider provider = new ServerBankRewardProvider(economy, Logger.getAnonymousLogger());

        RewardClaimResult result = handler(provider, ServerBankRewardProvider.MONEY_REWARD)
            .claim(player, reward(ServerBankRewardProvider.MONEY_REWARD, Map.of("amount", "25.50")));

        assertThat(result.succeeded()).isTrue();
        verify(economy).isMoneyAvailable();
        verify(economy).deposit(PLAYER_ID, 25.50);
    }

    @Test
    void moneyRewardRejectsInvalidPayloadWithoutPaying() {
        HavenEconomyService economy = mock(HavenEconomyService.class);
        Player player = mock(Player.class);
        ServerBankRewardProvider provider = new ServerBankRewardProvider(economy, Logger.getAnonymousLogger());

        RewardClaimResult result = handler(provider, ServerBankRewardProvider.MONEY_REWARD)
            .claim(player, reward(ServerBankRewardProvider.MONEY_REWARD, Map.of("amount", "nope")));

        assertThat(result.succeeded()).isFalse();
        assertThat(result.code()).isEqualTo("invalid-reward");
        verify(economy, never()).deposit(any(UUID.class), any(Double.class));
    }

    @Test
    void itemRewardHandlerIsRegistered() {
        ServerBankRewardProvider provider = new ServerBankRewardProvider(null, Logger.getAnonymousLogger());

        assertThat(provider.handler(ServerBankRewardProvider.ITEM_REWARD)).isPresent();
        assertThat(provider.rewards())
            .extracting(reward -> reward.rewardType())
            .contains(ServerBankRewardProvider.ITEM_REWARD);
    }

    @Test
    void unknownRewardTypeHasNoHandler() {
        ServerBankRewardProvider provider = new ServerBankRewardProvider(null, Logger.getAnonymousLogger());

        Optional<RewardHandler> handler = provider.handler("server-bank-command");

        assertThat(handler).isEmpty();
    }

    private static RewardHandler handler(ServerBankRewardProvider provider, String rewardType) {
        return provider.handler(rewardType).orElseThrow();
    }

    private static RewardRecord reward(String rewardType, Map<String, String> payload) {
        return new RewardRecord(
            1L,
            ServerBankRewardProvider.ID,
            rewardType,
            PLAYER_ID,
            "Server Bank Reward",
            payload,
            RewardStatus.PENDING,
            Instant.EPOCH,
            Instant.EPOCH.plusSeconds(60),
            null
        );
    }
}
