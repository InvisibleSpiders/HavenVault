package dev.invisiblespiders.havenvault.plugin.persistence.serverbank;

import java.time.Instant;

public record ServerBankVoteResultRecord(
    long voteId,
    String outcome,
    int yesVotes,
    int noVotes,
    int rerollVotes,
    String reason,
    Instant resolvedAt
) {}
