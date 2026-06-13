package dev.invisiblespiders.havenvault.plugin.persistence.serverbank;

import java.time.Instant;

public record ServerBankRefundRecord(
    long originalTransactionId,
    long refundTransactionId,
    String actorName,
    String reason,
    Instant createdAt
) {}
