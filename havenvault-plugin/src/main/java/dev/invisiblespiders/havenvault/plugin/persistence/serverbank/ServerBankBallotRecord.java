package dev.invisiblespiders.havenvault.plugin.persistence.serverbank;

import java.time.Instant;
import java.util.UUID;

public record ServerBankBallotRecord(
    long voteId,
    UUID playerId,
    String playerName,
    String choice,
    Instant createdAt
) {}
