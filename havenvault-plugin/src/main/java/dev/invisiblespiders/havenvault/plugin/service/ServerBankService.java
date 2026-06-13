package dev.invisiblespiders.havenvault.plugin.service;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.persistence.bank.BankAccountRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.bank.InsufficientBankBalanceException;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRefundRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionType;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankHistoryEntry;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankLedgerResult;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankMilestoneChange;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankMilestoneSnapshot;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankMilestones;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankRefundResult;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class ServerBankService {

    private static final String ECONOMY_UNAVAILABLE = "Economy is not available.";

    private final ServerBankRepository repository;
    private final BankAccountRepository bankRepository;
    private final HavenEconomyService economy;
    private final ServerBankMilestones milestones;

    public ServerBankService(ServerBankRepository repository, HavenEconomyService economy) {
        this(repository, null, economy, ServerBankMilestones.empty());
    }

    public ServerBankService(
        ServerBankRepository repository,
        HavenEconomyService economy,
        ServerBankMilestones milestones
    ) {
        this(repository, null, economy, milestones);
    }

    public ServerBankService(
        ServerBankRepository repository,
        BankAccountRepository bankRepository,
        HavenEconomyService economy
    ) {
        this(repository, bankRepository, economy, ServerBankMilestones.empty());
    }

    public ServerBankService(
        ServerBankRepository repository,
        BankAccountRepository bankRepository,
        HavenEconomyService economy,
        ServerBankMilestones milestones
    ) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.bankRepository = bankRepository;
        this.economy = economy;
        this.milestones = Objects.requireNonNull(milestones, "milestones");
    }

    public VaultResult<ServerBankBalanceRecord> balance() {
        try {
            return VaultResult.success(repository.balance());
        } catch (SQLException | RuntimeException e) {
            return serverBankError(e);
        }
    }

    public VaultResult<ServerBankBalanceRecord> donate(UUID playerId, String playerName, BigDecimal amount) {
        VaultResult<ServerBankLedgerResult> result = donateDetailed(playerId, playerName, amount);
        if (result.succeeded()) {
            return VaultResult.success(result.value().orElseThrow().balance());
        }
        return VaultResult.failure(result.failure().orElse(VaultFailure.STORAGE_ERROR), result.message());
    }

    public VaultResult<ServerBankLedgerResult> donateDetailed(UUID playerId, String playerName, BigDecimal amount) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(playerName, "playerName");
        Objects.requireNonNull(amount, "amount");
        if (economy == null || !economy.isMoneyAvailable()) return economyFailure();
        BigDecimal normalizedAmount = normalizePositive(amount);
        if (normalizedAmount == null) return amountPositiveFailure();

        double walletAmount = normalizedAmount.doubleValue();
        try {
            ServerBankMilestoneSnapshot previous = currentSnapshot();
            if (!economy.withdraw(playerId, walletAmount)) {
                return insufficientWalletBalance();
            }
            try {
                ServerBankBalanceRecord updated =
                    repository.recordDonation(playerId, playerName, normalizedAmount, "donation");
                return VaultResult.success(ledgerResult(previous, updated));
            } catch (SQLException | RuntimeException e) {
                return compensateWallet(playerId, walletAmount, e);
            }
        } catch (SQLException | RuntimeException e) {
            return serverBankError(e);
        }
    }

    public VaultResult<ServerBankBalanceRecord> adjust(BigDecimal amount, String actorName, String reason) {
        VaultResult<ServerBankLedgerResult> result = adjustDetailed(amount, actorName, reason);
        if (result.succeeded()) {
            return VaultResult.success(result.value().orElseThrow().balance());
        }
        return VaultResult.failure(result.failure().orElse(VaultFailure.STORAGE_ERROR), result.message());
    }

    public VaultResult<ServerBankLedgerResult> adjustDetailed(BigDecimal amount, String actorName, String reason) {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(actorName, "actorName");
        if (amount.compareTo(BigDecimal.ZERO) == 0) {
            return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Amount must be nonzero.");
        }

        try {
            ServerBankMilestoneSnapshot previous = currentSnapshot();
            ServerBankBalanceRecord updated = repository.recordAdminAdjustment(amount, actorName, reason);
            return VaultResult.success(ledgerResult(previous, updated));
        } catch (SQLException | RuntimeException e) {
            return serverBankError(e);
        }
    }

    public VaultResult<ServerBankLedgerResult> donateFromBank(UUID playerId, String playerName, BigDecimal amount) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(playerName, "playerName");
        Objects.requireNonNull(amount, "amount");
        if (bankRepository == null) {
            return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Bank persistence is not initialized.");
        }
        BigDecimal normalizedAmount = normalizePositive(amount);
        if (normalizedAmount == null) return amountPositiveFailure();

        try {
            ServerBankMilestoneSnapshot previous = currentSnapshot();
            bankRepository.applyWithdrawal(playerId, normalizedAmount);
            try {
                ServerBankBalanceRecord updated =
                    repository.recordDonation(playerId, playerName, normalizedAmount, "bank-transfer");
                return VaultResult.success(ledgerResult(previous, updated));
            } catch (SQLException | RuntimeException e) {
                return compensateBank(playerId, normalizedAmount, e);
            }
        } catch (InsufficientBankBalanceException e) {
            return VaultResult.failure(VaultFailure.INSUFFICIENT_FUNDS, e.getMessage());
        } catch (SQLException | RuntimeException e) {
            return serverBankError(e);
        }
    }

    public List<ServerBankTransactionRecord> recentTransactions(int limit) {
        try {
            return repository.recentTransactions(limit);
        } catch (SQLException | RuntimeException e) {
            return List.of();
        }
    }

    public VaultResult<List<ServerBankTransactionRecord>> recentPlayerContributions(int limit) {
        try {
            return VaultResult.success(repository.recentPlayerContributions(limit));
        } catch (SQLException | RuntimeException e) {
            return serverBankError(e);
        }
    }

    public VaultResult<List<ServerBankHistoryEntry>> recentAdminDeposits(int limit) {
        try {
            return VaultResult.success(historyEntries(repository.recentPlayerContributions(limit)));
        } catch (SQLException | RuntimeException e) {
            return serverBankError(e);
        }
    }

    public VaultResult<List<ServerBankHistoryEntry>> recentAdminTransactions(int limit) {
        try {
            return VaultResult.success(historyEntries(repository.recentTransactions(limit)));
        } catch (SQLException | RuntimeException e) {
            return serverBankError(e);
        }
    }

    public VaultResult<ServerBankRefundResult> refundDonation(
        long transactionId,
        String actorName,
        String reason
    ) {
        Objects.requireNonNull(actorName, "actorName");
        if (reason == null || reason.isBlank()) {
            return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Refund reason is required.");
        }
        String normalizedReason = reason.trim();

        try {
            Optional<ServerBankTransactionRecord> originalMaybe = repository.findTransaction(transactionId);
            if (originalMaybe.isEmpty()) {
                return VaultResult.failure(
                    VaultFailure.STORAGE_ERROR,
                    "Unknown server-bank transaction: " + transactionId
                );
            }

            ServerBankTransactionRecord original = originalMaybe.orElseThrow();
            if (!isRefundableDonation(original)) {
                return VaultResult.failure(
                    VaultFailure.STORAGE_ERROR,
                    "Server-bank transaction " + transactionId + " is not refundable."
                );
            }
            UUID playerId = original.playerId().orElse(null);
            if (playerId == null) {
                return VaultResult.failure(
                    VaultFailure.STORAGE_ERROR,
                    "Server-bank transaction " + transactionId + " has no player UUID."
                );
            }
            if (repository.findRefundByOriginalTransactionId(transactionId).isPresent()) {
                return VaultResult.failure(
                    VaultFailure.STORAGE_ERROR,
                    "Server-bank transaction " + transactionId + " is already refunded."
                );
            }

            ServerBankBalanceRecord currentBalance = repository.balance();
            if (currentBalance.balance().compareTo(original.amount()) < 0) {
                return VaultResult.failure(
                    VaultFailure.INSUFFICIENT_FUNDS,
                    "Insufficient server-bank balance for refund."
                );
            }
            if (economy == null || !economy.isMoneyAvailable()) return economyFailure();

            double refundAmount = original.amount().setScale(2, RoundingMode.HALF_UP).doubleValue();
            if (!economy.deposit(playerId, refundAmount)) {
                return VaultResult.failure(VaultFailure.ECONOMY_UNAVAILABLE, "Economy payout failed.");
            }

            try {
                ServerBankMilestoneSnapshot previous = milestones.snapshot(currentBalance.balance());
                ServerBankRefundRecord refund = repository.recordRefund(original, actorName, normalizedReason);
                ServerBankBalanceRecord updatedBalance = repository.balance();
                ServerBankMilestoneSnapshot current = milestones.snapshot(updatedBalance.balance());
                return VaultResult.success(new ServerBankRefundResult(
                    original,
                    refund,
                    updatedBalance,
                    ServerBankMilestoneChange.between(previous, current)
                ));
            } catch (SQLException | RuntimeException e) {
                return compensateRefundPayout(playerId, refundAmount, e);
            }
        } catch (SQLException | RuntimeException e) {
            return serverBankError(e);
        }
    }

    public ServerBankMilestoneSnapshot milestoneSnapshot() {
        return balance()
            .value()
            .map(record -> milestones.snapshot(record.balance()))
            .orElseGet(() -> milestones.snapshot(BigDecimal.ZERO));
    }

    private ServerBankMilestoneSnapshot currentSnapshot() throws SQLException {
        return milestones.snapshot(repository.balance().balance());
    }

    private List<ServerBankHistoryEntry> historyEntries(List<ServerBankTransactionRecord> transactions)
        throws SQLException {
        List<ServerBankHistoryEntry> entries = new ArrayList<>(transactions.size());
        for (ServerBankTransactionRecord transaction : transactions) {
            entries.add(new ServerBankHistoryEntry(
                transaction,
                repository.findRefundByOriginalTransactionId(transaction.id())
            ));
        }
        return List.copyOf(entries);
    }

    private ServerBankLedgerResult ledgerResult(
        ServerBankMilestoneSnapshot previous,
        ServerBankBalanceRecord updated
    ) {
        ServerBankMilestoneSnapshot current = milestones.snapshot(updated.balance());
        return new ServerBankLedgerResult(updated, ServerBankMilestoneChange.between(previous, current));
    }

    private static BigDecimal normalizePositive(BigDecimal amount) {
        BigDecimal normalized = amount.setScale(2, RoundingMode.HALF_UP);
        return normalized.compareTo(BigDecimal.ZERO) > 0 ? normalized : null;
    }

    private static boolean isRefundableDonation(ServerBankTransactionRecord transaction) {
        if (transaction.type() != ServerBankTransactionType.PLAYER_DONATION) return false;
        String reason = transaction.reason().orElse("");
        return reason.equals("donation") || reason.equals("bank-transfer");
    }

    private static <T> VaultResult<T> economyFailure() {
        return VaultResult.failure(VaultFailure.ECONOMY_UNAVAILABLE, ECONOMY_UNAVAILABLE);
    }

    private static <T> VaultResult<T> insufficientWalletBalance() {
        return VaultResult.failure(VaultFailure.INSUFFICIENT_FUNDS, "Insufficient wallet balance.");
    }

    private static <T> VaultResult<T> amountPositiveFailure() {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Amount must be positive.");
    }

    private VaultResult<ServerBankLedgerResult> compensateWallet(
        UUID playerId,
        double walletAmount,
        Exception repositoryFailure
    ) {
        try {
            if (economy.deposit(playerId, walletAmount)) {
                return serverBankError(repositoryFailure);
            }
            return VaultResult.failure(
                VaultFailure.STORAGE_ERROR,
                repositoryFailure.getMessage() + " Wallet compensation failed; staff must reconcile."
            );
        } catch (RuntimeException compensationFailure) {
            repositoryFailure.addSuppressed(compensationFailure);
            return VaultResult.failure(
                VaultFailure.STORAGE_ERROR,
                repositoryFailure.getMessage()
                    + " Wallet compensation failed: "
                    + compensationFailure.getMessage()
                    + "; staff must reconcile."
            );
        }
    }

    private VaultResult<ServerBankLedgerResult> compensateBank(
        UUID playerId,
        BigDecimal amount,
        Exception repositoryFailure
    ) {
        try {
            bankRepository.applyDeposit(playerId, amount);
            return serverBankError(repositoryFailure);
        } catch (SQLException | RuntimeException compensationFailure) {
            repositoryFailure.addSuppressed(compensationFailure);
            return VaultResult.failure(
                VaultFailure.STORAGE_ERROR,
                repositoryFailure.getMessage()
                    + " Bank compensation failed: "
                    + compensationFailure.getMessage()
                    + "; staff must reconcile."
            );
        }
    }

    private VaultResult<ServerBankRefundResult> compensateRefundPayout(
        UUID playerId,
        double refundAmount,
        Exception repositoryFailure
    ) {
        try {
            if (economy.withdraw(playerId, refundAmount)) {
                return serverBankError(repositoryFailure);
            }
            return VaultResult.failure(
                VaultFailure.STORAGE_ERROR,
                repositoryFailure.getMessage()
                    + " Refund compensation failed; staff must complete manual reconciliation."
            );
        } catch (RuntimeException compensationFailure) {
            repositoryFailure.addSuppressed(compensationFailure);
            return VaultResult.failure(
                VaultFailure.STORAGE_ERROR,
                repositoryFailure.getMessage()
                    + " Refund compensation failed: "
                    + compensationFailure.getMessage()
                    + "; staff must complete manual reconciliation."
            );
        }
    }

    private static <T> VaultResult<T> serverBankError(Exception e) {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, e.getMessage());
    }
}
