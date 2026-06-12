package dev.invisiblespiders.havenvault.plugin.service;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.persistence.bank.BankAccountRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.bank.InsufficientBankBalanceException;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionRecord;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankLedgerResult;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankMilestoneChange;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankMilestoneSnapshot;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankMilestones;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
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

    public ServerBankMilestoneSnapshot milestoneSnapshot() {
        return balance()
            .value()
            .map(record -> milestones.snapshot(record.balance()))
            .orElseGet(() -> milestones.snapshot(BigDecimal.ZERO));
    }

    private ServerBankMilestoneSnapshot currentSnapshot() throws SQLException {
        return milestones.snapshot(repository.balance().balance());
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

    private static <T> VaultResult<T> serverBankError(Exception e) {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, e.getMessage());
    }
}
