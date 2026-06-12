package dev.invisiblespiders.havenvault.plugin.service;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionRecord;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class ServerBankService {

    private static final String ECONOMY_UNAVAILABLE = "Economy is not available.";

    private final ServerBankRepository repository;
    private final HavenEconomyService economy;

    public ServerBankService(ServerBankRepository repository, HavenEconomyService economy) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.economy = economy;
    }

    public VaultResult<ServerBankBalanceRecord> balance() {
        try {
            return VaultResult.success(repository.balance());
        } catch (SQLException | RuntimeException e) {
            return serverBankError(e);
        }
    }

    public VaultResult<ServerBankBalanceRecord> donate(UUID playerId, String playerName, BigDecimal amount) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(playerName, "playerName");
        Objects.requireNonNull(amount, "amount");
        if (economy == null || !economy.isMoneyAvailable()) return economyFailure();
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Amount must be positive.");
        }

        double walletAmount = amount.setScale(2, RoundingMode.HALF_UP).doubleValue();
        if (!economy.has(playerId, walletAmount)) {
            return insufficientWalletBalance();
        }

        try {
            if (!economy.withdraw(playerId, walletAmount)) {
                return insufficientWalletBalance();
            }
            try {
                return VaultResult.success(repository.recordDonation(playerId, playerName, amount, "donation"));
            } catch (SQLException | RuntimeException e) {
                economy.deposit(playerId, walletAmount);
                return serverBankError(e);
            }
        } catch (RuntimeException e) {
            return serverBankError(e);
        }
    }

    public VaultResult<ServerBankBalanceRecord> adjust(BigDecimal amount, String actorName, String reason) {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(actorName, "actorName");
        if (amount.compareTo(BigDecimal.ZERO) == 0) {
            return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Amount must be nonzero.");
        }

        try {
            return VaultResult.success(repository.recordAdminAdjustment(amount, actorName, reason));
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

    private static VaultResult<ServerBankBalanceRecord> economyFailure() {
        return VaultResult.failure(VaultFailure.ECONOMY_UNAVAILABLE, ECONOMY_UNAVAILABLE);
    }

    private static VaultResult<ServerBankBalanceRecord> insufficientWalletBalance() {
        return VaultResult.failure(VaultFailure.INSUFFICIENT_FUNDS, "Insufficient wallet balance.");
    }

    private static <T> VaultResult<T> serverBankError(Exception e) {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, e.getMessage());
    }
}
