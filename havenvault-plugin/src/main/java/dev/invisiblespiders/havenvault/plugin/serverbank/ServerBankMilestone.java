package dev.invisiblespiders.havenvault.plugin.serverbank;

import java.math.BigDecimal;
import java.util.Objects;

public record ServerBankMilestone(
    String id,
    String displayName,
    BigDecimal amount,
    BigDecimal bonusInterestRate
) {
    public ServerBankMilestone {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(bonusInterestRate, "bonusInterestRate");
    }
}
