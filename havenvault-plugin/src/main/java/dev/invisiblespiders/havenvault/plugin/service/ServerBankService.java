package dev.invisiblespiders.havenvault.plugin.service;

import dev.invisiblespiders.haven.api.reward.HavenRewardService;
import dev.invisiblespiders.haven.api.reward.RewardRecord;
import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.persistence.bank.BankAccountRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.bank.InsufficientBankBalanceException;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankEventExecutionRecord;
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
import dev.invisiblespiders.havenvault.plugin.serverbank.event.ServerBankEventAction;
import dev.invisiblespiders.havenvault.plugin.serverbank.reward.ServerBankRewardProvider;
import dev.invisiblespiders.havenvault.plugin.serverbank.reward.ServerBankRewardSettings;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Logger;

public final class ServerBankService {

    private static final String ECONOMY_UNAVAILABLE = "Economy is not available.";

    private final ServerBankRepository repository;
    private final BankAccountRepository bankRepository;
    private final HavenEconomyService economy;
    private final ServerBankMilestones milestones;
    private final HavenRewardService rewardService;
    private final ServerBankRewardSettings rewardSettings;
    private final Clock clock;
    private final Logger logger;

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
        this(repository, bankRepository, economy, milestones, null, null, Clock.systemUTC(), null);
    }

    public ServerBankService(
        ServerBankRepository repository,
        BankAccountRepository bankRepository,
        HavenEconomyService economy,
        ServerBankMilestones milestones,
        HavenRewardService rewardService,
        ServerBankRewardSettings rewardSettings,
        Clock clock,
        Logger logger
    ) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.bankRepository = bankRepository;
        this.economy = economy;
        this.milestones = Objects.requireNonNull(milestones, "milestones");
        this.rewardService = rewardService;
        this.rewardSettings = rewardSettings == null
            ? new ServerBankRewardSettings(java.time.Duration.ofDays(7))
            : rewardSettings;
        this.clock = Objects.requireNonNull(clock, "clock");
        this.logger = logger == null ? Logger.getAnonymousLogger() : logger;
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

    public VaultResult<Void> queueEventReward(
        long voteId,
        String eventId,
        UUID playerId,
        String playerName,
        ServerBankEventAction action
    ) {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(playerName, "playerName");
        Objects.requireNonNull(action, "action");

        return switch (action.type()) {
            case PAY -> queueMoneyReward(voteId, eventId, playerId, playerName, action);
            case ITEM -> queueItemReward(voteId, eventId, playerId, playerName, action);
            case CONSOLE_COMMAND -> VaultResult.success();
            default -> VaultResult.failure(
                VaultFailure.STORAGE_ERROR,
                "Server-bank action cannot be queued: " + action.type()
            );
        };
    }

    public VaultResult<ServerBankEventExecutionRecord> executeQueuedRewardAction(
        long voteId,
        String eventId,
        UUID playerId,
        String playerName,
        ServerBankEventAction action
    ) {
        VaultResult<Void> queueResult = queueEventReward(voteId, eventId, playerId, playerName, action);
        String status = queueResult.succeeded() ? "SUCCESS" : "FAILED";
        String details = switch (action.type()) {
            case PAY -> queueResult.succeeded()
                ? "Queued money reward for " + playerName
                : queueResult.message();
            case ITEM -> queueResult.succeeded()
                ? "Queued item reward for " + playerName
                : queueResult.message();
            case CONSOLE_COMMAND -> "Console commands are immediate-only and are not queued.";
            default -> queueResult.message();
        };
        return recordEventExecution(voteId, eventId, action.type().name(), status, details);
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

    private VaultResult<ServerBankEventExecutionRecord> recordEventExecution(
        long voteId,
        String eventId,
        String actionType,
        String status,
        String details
    ) {
        try {
            return VaultResult.success(repository.recordEventExecution(voteId, eventId, actionType, status, details));
        } catch (SQLException | RuntimeException e) {
            return serverBankError(e);
        }
    }

    private ServerBankLedgerResult ledgerResult(
        ServerBankMilestoneSnapshot previous,
        ServerBankBalanceRecord updated
    ) {
        ServerBankMilestoneSnapshot current = milestones.snapshot(updated.balance());
        return new ServerBankLedgerResult(updated, ServerBankMilestoneChange.between(previous, current));
    }

    private VaultResult<Void> queueMoneyReward(
        long voteId,
        String eventId,
        UUID playerId,
        String playerName,
        ServerBankEventAction action
    ) {
        BigDecimal amount = action.amount().orElse(null);
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Server-bank money reward amount is invalid.");
        }
        return enqueueReward(
            playerId,
            ServerBankRewardProvider.MONEY_REWARD,
            "Server Bank Money Reward",
            baseRewardPayload(voteId, eventId, playerName, Map.of(
                "amount", amount.setScale(2, RoundingMode.HALF_UP).toPlainString()
            ))
        );
    }

    private VaultResult<Void> queueItemReward(
        long voteId,
        String eventId,
        UUID playerId,
        String playerName,
        ServerBankEventAction action
    ) {
        org.bukkit.Material material = action.material().orElse(null);
        if (material == null) {
            return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Server-bank item reward material is invalid.");
        }
        int amount = Math.max(1, action.itemAmount());
        return enqueueReward(
            playerId,
            ServerBankRewardProvider.ITEM_REWARD,
            "Server Bank Item Reward",
            baseRewardPayload(voteId, eventId, playerName, Map.of(
                "material", material.name(),
                "amount", Integer.toString(amount)
            ))
        );
    }

    private VaultResult<Void> enqueueReward(
        UUID playerId,
        String rewardType,
        String displayText,
        Map<String, String> payload
    ) {
        if (rewardService == null) {
            logger.severe("HavenRewardService is unavailable; skipping server-bank reward queue for " + playerId);
            return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Reward service is not available.");
        }
        Instant expiresAt = clock.instant().plus(rewardSettings.expireAfter());
        try {
            if (rewardAlreadyPending(playerId, rewardType, payload)) {
                return VaultResult.success();
            }
            rewardService.enqueue(
                playerId,
                ServerBankRewardProvider.ID,
                rewardType,
                displayText,
                payload,
                expiresAt
            );
            return VaultResult.success();
        } catch (RuntimeException e) {
            return VaultResult.failure(VaultFailure.STORAGE_ERROR, e.getMessage());
        }
    }

    private boolean rewardAlreadyPending(UUID playerId, String rewardType, Map<String, String> payload) {
        List<RewardRecord> pending = rewardService.pending(playerId);
        return pending.stream().anyMatch(reward ->
            reward.providerId().equals(ServerBankRewardProvider.ID)
                && reward.rewardType().equals(rewardType)
                && reward.payload().equals(payload)
        );
    }

    private static Map<String, String> baseRewardPayload(
        long voteId,
        String eventId,
        String playerName,
        Map<String, String> rewardPayload
    ) {
        java.util.LinkedHashMap<String, String> payload = new java.util.LinkedHashMap<>();
        payload.put("vote_id", Long.toString(voteId));
        payload.put("event_id", eventId);
        payload.put("player_name", playerName);
        payload.putAll(rewardPayload);
        return Map.copyOf(payload);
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
