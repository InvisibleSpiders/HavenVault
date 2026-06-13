package dev.invisiblespiders.havenvault.plugin.persistence.serverbank;

import java.math.BigDecimal;
import java.time.Instant;

public record ServerBankInterestBoostRecord(
    long id,
    long voteId,
    String displayName,
    BigDecimal rate,
    Instant startsAt,
    Instant expiresAt,
    Instant createdAt
) {}
