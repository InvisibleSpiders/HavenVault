package dev.invisiblespiders.havenvault.plugin.persistence.serverbank;

import java.time.Instant;

public record ServerBankEventExecutionRecord(
    long id,
    long voteId,
    String eventId,
    String actionType,
    String status,
    String details,
    Instant createdAt
) {}
