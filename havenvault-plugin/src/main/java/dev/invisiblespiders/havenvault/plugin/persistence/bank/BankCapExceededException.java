package dev.invisiblespiders.havenvault.plugin.persistence.bank;

import java.math.BigDecimal;

public final class BankCapExceededException extends RuntimeException {
    public BankCapExceededException(BigDecimal cap) {
        super("Bank balance is at its cap of " + cap + ".");
    }
}
