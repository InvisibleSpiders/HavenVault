package dev.invisiblespiders.havenvault.plugin.persistence.serverbank;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public record ServerBankQueuedRewardRecord(
    long id,
    long voteId,
    String eventId,
    UUID playerId,
    String playerName,
    String rewardType,
    String payload,
    String status,
    Instant createdAt,
    Instant expiresAt,
    Optional<Instant> claimedAt,
    Optional<Instant> expiredAt
) {}
