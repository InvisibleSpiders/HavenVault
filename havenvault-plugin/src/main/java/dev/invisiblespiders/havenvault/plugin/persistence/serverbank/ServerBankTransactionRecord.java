package dev.invisiblespiders.havenvault.plugin.persistence.serverbank;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public record ServerBankTransactionRecord(
    long id,
    ServerBankTransactionType type,
    BigDecimal amount,
    BigDecimal balanceAfter,
    Optional<UUID> playerId,
    Optional<String> playerName,
    Optional<String> actorName,
    Optional<String> reason,
    Instant createdAt
) {}
