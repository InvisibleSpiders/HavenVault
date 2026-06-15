package dev.invisiblespiders.havenvault.plugin.serverbank.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankEventExecutionRecord;
import dev.invisiblespiders.havenvault.plugin.service.ServerBankService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class ServerBankEventExecutorTest {
    private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-000000000606");

    @Test
    void queuesOnlyOfflineEligiblePayAndItemActions() {
        ServerBankService service = mock(ServerBankService.class);
        ServerBankEventExecutor executor = new ServerBankEventExecutor(service);
        ServerBankEventExecutor.RewardRecipient recipient =
            new ServerBankEventExecutor.RewardRecipient(PLAYER_ID, "SpiderFriend");
        ServerBankEventAction pay = action(ServerBankEventAction.Type.PAY, true);
        ServerBankEventAction item = new ServerBankEventAction(
            ServerBankEventAction.Type.ITEM,
            "eligible-voters-and-online",
            List.of(),
            List.of(),
            Optional.empty(),
            Optional.of(Material.DIAMOND),
            3,
            Optional.empty(),
            true
        );
        ServerBankEventAction command = action(ServerBankEventAction.Type.CONSOLE_COMMAND, true);
        ServerBankEventAction onlineOnly = action(ServerBankEventAction.Type.PAY, false);
        when(service.executeQueuedRewardAction(50L, "community-payout", PLAYER_ID, "SpiderFriend", pay))
            .thenReturn(VaultResult.success(execution(1L)));
        when(service.executeQueuedRewardAction(50L, "community-payout", PLAYER_ID, "SpiderFriend", item))
            .thenReturn(VaultResult.success(execution(2L)));

        VaultResult<List<ServerBankEventExecutionRecord>> result = executor.queueOfflineRewards(
            50L,
            new ServerBankEventDefinition(
                "community-payout",
                "Community Payout",
                "Pays players",
                ServerBankEventCost.fixed(new BigDecimal("100.00")),
                List.of(pay, item, command, onlineOnly)
            ),
            List.of(recipient)
        );

        assertThat(result.succeeded()).isTrue();
        assertThat(result.value().orElseThrow()).hasSize(2);
        verify(service).executeQueuedRewardAction(50L, "community-payout", PLAYER_ID, "SpiderFriend", pay);
        verify(service).executeQueuedRewardAction(50L, "community-payout", PLAYER_ID, "SpiderFriend", item);
        verify(service, never()).executeQueuedRewardAction(50L, "community-payout", PLAYER_ID, "SpiderFriend", command);
        verify(service, never()).executeQueuedRewardAction(50L, "community-payout", PLAYER_ID, "SpiderFriend", onlineOnly);
    }

    private static ServerBankEventAction action(ServerBankEventAction.Type type, boolean queueOffline) {
        return new ServerBankEventAction(
            type,
            "eligible-voters-and-online",
            List.of(),
            type == ServerBankEventAction.Type.CONSOLE_COMMAND ? List.of("say hello") : List.of(),
            type == ServerBankEventAction.Type.PAY ? Optional.of(new BigDecimal("10.00")) : Optional.empty(),
            Optional.empty(),
            1,
            Optional.empty(),
            queueOffline
        );
    }

    private static ServerBankEventExecutionRecord execution(long id) {
        return new ServerBankEventExecutionRecord(
            id,
            50L,
            "community-payout",
            "PAY",
            "SUCCESS",
            "queued",
            Instant.EPOCH
        );
    }
}
