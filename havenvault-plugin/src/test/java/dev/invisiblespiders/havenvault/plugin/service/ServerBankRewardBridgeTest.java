package dev.invisiblespiders.havenvault.plugin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.invisiblespiders.haven.api.reward.HavenRewardService;
import dev.invisiblespiders.haven.api.reward.RewardRecord;
import dev.invisiblespiders.haven.api.reward.RewardStatus;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.persistence.bank.BankAccountRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankEventExecutionRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRepository;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankMilestones;
import dev.invisiblespiders.havenvault.plugin.serverbank.event.ServerBankEventAction;
import dev.invisiblespiders.havenvault.plugin.serverbank.reward.ServerBankRewardProvider;
import dev.invisiblespiders.havenvault.plugin.serverbank.reward.ServerBankRewardSettings;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ServerBankRewardBridgeTest {
    private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-000000000505");
    private static final Instant NOW = Instant.parse("2026-06-14T12:00:00Z");

    @Test
    void queuesMoneyRewardsThroughCoreRewardService() {
        HavenRewardService rewards = mock(HavenRewardService.class);
        ServerBankService service = service(rewards, Duration.ofDays(7));

        VaultResult<Void> result = service.queueEventReward(
            42L,
            "community-payout",
            PLAYER_ID,
            "SpiderFriend",
            new ServerBankEventAction(
                ServerBankEventAction.Type.PAY,
                "eligible-voters-and-online",
                List.of(),
                List.of(),
                Optional.of(new BigDecimal("12.345")),
                Optional.empty(),
                1,
                Optional.empty(),
                true
            )
        );

        assertThat(result.succeeded()).isTrue();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> payload = ArgumentCaptor.forClass(Map.class);
        verify(rewards).enqueue(
            eq(PLAYER_ID),
            eq(ServerBankRewardProvider.ID),
            eq(ServerBankRewardProvider.MONEY_REWARD),
            eq("Server Bank Money Reward"),
            payload.capture(),
            eq(NOW.plus(Duration.ofDays(7)))
        );
        assertThat(payload.getValue()).containsEntry("amount", "12.35");
        assertThat(payload.getValue()).containsEntry("vote_id", "42");
        assertThat(payload.getValue()).containsEntry("event_id", "community-payout");
        assertThat(payload.getValue()).containsEntry("player_name", "SpiderFriend");
    }

    @Test
    void queuesItemRewardsThroughCoreRewardService() {
        HavenRewardService rewards = mock(HavenRewardService.class);
        ServerBankService service = service(rewards, Duration.ofHours(6));

        VaultResult<Void> result = service.queueEventReward(
            43L,
            "diamond-gift",
            PLAYER_ID,
            "SpiderFriend",
            new ServerBankEventAction(
                ServerBankEventAction.Type.ITEM,
                "eligible-voters-and-online",
                List.of(),
                List.of(),
                Optional.empty(),
                Optional.of(Material.DIAMOND),
                5,
                Optional.empty(),
                true
            )
        );

        assertThat(result.succeeded()).isTrue();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> payload = ArgumentCaptor.forClass(Map.class);
        verify(rewards).enqueue(
            eq(PLAYER_ID),
            eq(ServerBankRewardProvider.ID),
            eq(ServerBankRewardProvider.ITEM_REWARD),
            eq("Server Bank Item Reward"),
            payload.capture(),
            eq(NOW.plus(Duration.ofHours(6)))
        );
        assertThat(payload.getValue()).containsEntry("material", "DIAMOND");
        assertThat(payload.getValue()).containsEntry("amount", "5");
    }

    @Test
    void consoleCommandActionsAreNotQueued() {
        HavenRewardService rewards = mock(HavenRewardService.class);
        ServerBankService service = service(rewards, Duration.ofDays(7));

        VaultResult<Void> result = service.queueEventReward(
            44L,
            "global-command",
            PLAYER_ID,
            "SpiderFriend",
            new ServerBankEventAction(
                ServerBankEventAction.Type.CONSOLE_COMMAND,
                "eligible-online",
                List.of(),
                List.of("say hello"),
                Optional.empty(),
                Optional.empty(),
                1,
                Optional.empty(),
                false
            )
        );

        assertThat(result.succeeded()).isTrue();
        verify(rewards, never()).enqueue(any(), any(), any(), any(), any(), any());
    }

    @Test
    void executionPathQueuesRewardAndRecordsExecution() throws Exception {
        HavenRewardService rewards = mock(HavenRewardService.class);
        ServerBankRepository repository = mock(ServerBankRepository.class);
        ServerBankEventExecutionRecord execution = execution(10L, "SUCCESS");
        org.mockito.Mockito.when(repository.recordEventExecution(
            46L,
            "community-payout",
            "PAY",
            "SUCCESS",
            "Queued money reward for SpiderFriend"
        )).thenReturn(execution);
        ServerBankService service = service(repository, rewards, Duration.ofDays(7));

        VaultResult<ServerBankEventExecutionRecord> result = service.executeQueuedRewardAction(
            46L,
            "community-payout",
            PLAYER_ID,
            "SpiderFriend",
            new ServerBankEventAction(
                ServerBankEventAction.Type.PAY,
                "eligible-voters-and-online",
                List.of(),
                List.of(),
                Optional.of(new BigDecimal("10.00")),
                Optional.empty(),
                1,
                Optional.empty(),
                true
            )
        );

        assertThat(result.succeeded()).isTrue();
        assertThat(result.value()).contains(execution);
        verify(rewards).enqueue(
            eq(PLAYER_ID),
            eq(ServerBankRewardProvider.ID),
            eq(ServerBankRewardProvider.MONEY_REWARD),
            eq("Server Bank Money Reward"),
            any(),
            eq(NOW.plus(Duration.ofDays(7)))
        );
    }

    @Test
    void executionPathRecordsConsoleCommandsWithoutQueueing() throws Exception {
        HavenRewardService rewards = mock(HavenRewardService.class);
        ServerBankRepository repository = mock(ServerBankRepository.class);
        ServerBankEventExecutionRecord execution = execution(11L, "SUCCESS");
        org.mockito.Mockito.when(repository.recordEventExecution(
            47L,
            "command-celebration",
            "CONSOLE_COMMAND",
            "SUCCESS",
            "Console commands are immediate-only and are not queued."
        )).thenReturn(execution);
        ServerBankService service = service(repository, rewards, Duration.ofDays(7));

        VaultResult<ServerBankEventExecutionRecord> result = service.executeQueuedRewardAction(
            47L,
            "command-celebration",
            PLAYER_ID,
            "SpiderFriend",
            new ServerBankEventAction(
                ServerBankEventAction.Type.CONSOLE_COMMAND,
                "eligible-online",
                List.of(),
                List.of("say hi"),
                Optional.empty(),
                Optional.empty(),
                1,
                Optional.empty(),
                false
            )
        );

        assertThat(result.succeeded()).isTrue();
        assertThat(result.value()).contains(execution);
        verify(rewards, never()).enqueue(any(), any(), any(), any(), any(), any());
    }

    @Test
    void missingRewardServiceSkipsQueueing() {
        ServerBankService service = service(null, Duration.ofDays(7));

        VaultResult<Void> result = service.queueEventReward(
            45L,
            "community-payout",
            PLAYER_ID,
            "SpiderFriend",
            new ServerBankEventAction(
                ServerBankEventAction.Type.PAY,
                "eligible-voters-and-online",
                List.of(),
                List.of(),
                Optional.of(new BigDecimal("10.00")),
                Optional.empty(),
                1,
                Optional.empty(),
                true
            )
        );

        assertThat(result.succeeded()).isFalse();
        assertThat(result.message()).contains("Reward service is not available");
    }

    @Test
    void existingPendingCoreRewardPreventsDuplicateQueueOnRetry() {
        HavenRewardService rewards = mock(HavenRewardService.class);
        ServerBankService service = service(rewards, Duration.ofDays(7));
        Map<String, String> payload = Map.of(
            "amount", "10.00",
            "vote_id", "48",
            "event_id", "community-payout",
            "player_name", "SpiderFriend"
        );
        when(rewards.pending(PLAYER_ID)).thenReturn(List.of(reward(ServerBankRewardProvider.MONEY_REWARD, payload)));

        VaultResult<Void> result = service.queueEventReward(
            48L,
            "community-payout",
            PLAYER_ID,
            "SpiderFriend",
            new ServerBankEventAction(
                ServerBankEventAction.Type.PAY,
                "eligible-voters-and-online",
                List.of(),
                List.of(),
                Optional.of(new BigDecimal("10.00")),
                Optional.empty(),
                1,
                Optional.empty(),
                true
            )
        );

        assertThat(result.succeeded()).isTrue();
        verify(rewards, never()).enqueue(any(), any(), any(), any(), any(), any());
    }

    private static ServerBankService service(HavenRewardService rewardService, Duration expireAfter) {
        return service(mock(ServerBankRepository.class), rewardService, expireAfter);
    }

    private static ServerBankService service(
        ServerBankRepository repository,
        HavenRewardService rewardService,
        Duration expireAfter
    ) {
        return new ServerBankService(
            repository,
            mock(BankAccountRepository.class),
            null,
            ServerBankMilestones.empty(),
            rewardService,
            new ServerBankRewardSettings(expireAfter),
            Clock.fixed(NOW, ZoneOffset.UTC),
            Logger.getAnonymousLogger()
        );
    }

    private static RewardRecord reward(String rewardType, Map<String, String> payload) {
        return new RewardRecord(
            200L,
            ServerBankRewardProvider.ID,
            rewardType,
            PLAYER_ID,
            "Server Bank Reward",
            payload,
            RewardStatus.PENDING,
            NOW,
            NOW.plus(Duration.ofDays(7)),
            null
        );
    }

    private static ServerBankEventExecutionRecord execution(long id, String status) {
        return new ServerBankEventExecutionRecord(
            id,
            46L,
            "community-payout",
            "PAY",
            status,
            "details",
            NOW
        );
    }
}
