package dev.invisiblespiders.havenvault.plugin.serverbank.event;

import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankEventExecutionRecord;
import dev.invisiblespiders.havenvault.plugin.service.ServerBankService;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class ServerBankEventExecutor {
    private final ServerBankService serverBankService;

    public ServerBankEventExecutor(ServerBankService serverBankService) {
        this.serverBankService = Objects.requireNonNull(serverBankService, "serverBankService");
    }

    public VaultResult<List<ServerBankEventExecutionRecord>> queueOfflineRewards(
        long voteId,
        ServerBankEventDefinition event,
        Collection<RewardRecipient> recipients
    ) {
        Objects.requireNonNull(event, "event");
        Objects.requireNonNull(recipients, "recipients");
        List<ServerBankEventExecutionRecord> executions = new ArrayList<>();
        for (ServerBankEventAction action : event.actions()) {
            if (!canQueueOffline(action)) continue;
            for (RewardRecipient recipient : recipients) {
                VaultResult<ServerBankEventExecutionRecord> result =
                    serverBankService.executeQueuedRewardAction(
                        voteId,
                        event.id(),
                        recipient.playerId(),
                        recipient.playerName(),
                        action
                    );
                if (!result.succeeded()) {
                    return VaultResult.failure(
                        result.failure().orElse(VaultFailure.STORAGE_ERROR),
                        result.message()
                    );
                }
                result.value().ifPresent(executions::add);
            }
        }
        return VaultResult.success(List.copyOf(executions));
    }

    private static boolean canQueueOffline(ServerBankEventAction action) {
        return action.queueOfflineVoters()
            && (action.type() == ServerBankEventAction.Type.PAY || action.type() == ServerBankEventAction.Type.ITEM);
    }

    public record RewardRecipient(UUID playerId, String playerName) {
        public RewardRecipient {
            Objects.requireNonNull(playerId, "playerId");
            Objects.requireNonNull(playerName, "playerName");
        }
    }
}
