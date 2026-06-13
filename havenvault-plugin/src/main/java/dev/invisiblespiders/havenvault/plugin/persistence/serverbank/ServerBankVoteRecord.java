package dev.invisiblespiders.havenvault.plugin.persistence.serverbank;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

public record ServerBankVoteRecord(
    long id,
    String eventId,
    String displayName,
    String summary,
    BigDecimal cost,
    Optional<BigDecimal> rerollCost,
    boolean rerollAllowed,
    String status,
    String eventSnapshot,
    Instant createdAt,
    Instant closesAt
) {}
