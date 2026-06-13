package dev.invisiblespiders.havenvault.plugin.serverbank.event;

import java.math.BigDecimal;
import java.util.Optional;

public record ServerBankEventCost(
    Type type,
    Optional<BigDecimal> amount,
    Optional<BigDecimal> min,
    Optional<BigDecimal> max
) {
    public enum Type {
        FIXED,
        RANGE
    }

    public static ServerBankEventCost fixed(BigDecimal amount) {
        return new ServerBankEventCost(Type.FIXED, Optional.of(amount), Optional.empty(), Optional.empty());
    }

    public static ServerBankEventCost range(BigDecimal min, BigDecimal max) {
        return new ServerBankEventCost(Type.RANGE, Optional.empty(), Optional.of(min), Optional.of(max));
    }
}
