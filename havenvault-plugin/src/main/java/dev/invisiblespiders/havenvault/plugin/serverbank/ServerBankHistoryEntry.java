package dev.invisiblespiders.havenvault.plugin.serverbank;

import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRefundRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionRecord;
import java.util.Optional;

public record ServerBankHistoryEntry(
    ServerBankTransactionRecord transaction,
    Optional<ServerBankRefundRecord> refund
) {
    public boolean refunded() {
        return refund.isPresent();
    }
}
