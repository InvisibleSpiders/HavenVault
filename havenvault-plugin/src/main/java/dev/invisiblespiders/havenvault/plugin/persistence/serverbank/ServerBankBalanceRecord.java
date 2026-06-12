package dev.invisiblespiders.havenvault.plugin.persistence.serverbank;

import java.math.BigDecimal;
import java.time.Instant;

public record ServerBankBalanceRecord(
    BigDecimal balance,
    Instant updatedAt
) {}
