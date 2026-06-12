package dev.invisiblespiders.havenvault.plugin.serverbank;

import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
import java.util.Objects;
import java.util.Optional;

public record ServerBankLedgerResult(
    ServerBankBalanceRecord balance,
    Optional<ServerBankMilestoneChange> milestoneChange
) {
    public ServerBankLedgerResult {
        Objects.requireNonNull(balance, "balance");
        Objects.requireNonNull(milestoneChange, "milestoneChange");
    }
}
