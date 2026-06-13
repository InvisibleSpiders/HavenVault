package dev.invisiblespiders.havenvault.plugin.serverbank;

import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRefundRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionRecord;
import java.util.Optional;

public record ServerBankRefundResult(
    ServerBankTransactionRecord original,
    ServerBankRefundRecord refund,
    ServerBankBalanceRecord balance,
    Optional<ServerBankMilestoneChange> milestoneChange
) {}
