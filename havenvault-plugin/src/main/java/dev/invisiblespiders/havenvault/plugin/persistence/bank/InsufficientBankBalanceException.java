package dev.invisiblespiders.havenvault.plugin.persistence.bank;

import java.math.BigDecimal;

public final class InsufficientBankBalanceException extends RuntimeException {
    public InsufficientBankBalanceException(BigDecimal balance) {
        super("Insufficient bank balance. Current balance: " + balance + ".");
    }
}
