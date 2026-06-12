package dev.invisiblespiders.havenvault.plugin.service;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.plugin.bank.AccrualResult;
import dev.invisiblespiders.havenvault.plugin.bank.BankInterestEngine;
import dev.invisiblespiders.havenvault.plugin.persistence.bank.BankAccountRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.bank.BankAccountRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.bank.BankCapExceededException;
import dev.invisiblespiders.havenvault.plugin.persistence.bank.InsufficientBankBalanceException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class BankServiceImpl implements HavenVaultBankService {

    private static final String ECONOMY_UNAVAILABLE = "Economy is not available.";
    private static final String PERSISTENCE_NOT_INITIALIZED =
        "Bank persistence is not initialized.";

    private final BankAccountRepository repository;
    private final HavenEconomyService economy;
    private final BankInterestEngine interestEngine;

    /** Full constructor — used in production. */
    public BankServiceImpl(
        BankAccountRepository repository,
        HavenEconomyService economy,
        BankInterestEngine interestEngine
    ) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.economy = economy; // nullable — economy may be unavailable
        this.interestEngine = Objects.requireNonNull(interestEngine, "interestEngine");
    }

    /** No-op stub constructor — used when persistence is not available. */
    public BankServiceImpl() {
        this.repository = null;
        this.economy = null;
        this.interestEngine = null;
    }

    @Override
    public BankAccountView account(UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        if (repository == null) return defaultAccount(playerId);
        try {
            return toView(repository.getOrCreate(playerId));
        } catch (SQLException e) {
            return defaultAccount(playerId);
        }
    }

    @Override
    public VaultResult<BankAccountView> deposit(UUID playerId, BigDecimal amount) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(amount, "amount");
        if (repository == null) return persistenceFailure();
        if (economy == null || !economy.isMoneyAvailable()) return economyFailure();
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Amount must be positive.");
        }

        double walletAmount = amount.setScale(2, RoundingMode.HALF_UP).doubleValue();
        if (!economy.has(playerId, walletAmount)) {
            return VaultResult.failure(VaultFailure.INSUFFICIENT_FUNDS,
                "Insufficient wallet balance.");
        }

        try {
            // Withdraw from wallet first; compensate on DB failure
            if (!economy.withdraw(playerId, walletAmount)) {
                return VaultResult.failure(VaultFailure.INSUFFICIENT_FUNDS,
                    "Insufficient wallet balance.");
            }
            try {
                BankAccountRecord updated = repository.applyDeposit(playerId, amount);
                return VaultResult.success(toView(updated));
            } catch (BankCapExceededException e) {
                economy.deposit(playerId, walletAmount); // compensate
                return VaultResult.failure(VaultFailure.SLOT_FULL, e.getMessage());
            } catch (SQLException | RuntimeException e) {
                economy.deposit(playerId, walletAmount); // compensate
                return bankError(e);
            }
        } catch (RuntimeException e) {
            return bankError(e);
        }
    }

    @Override
    public VaultResult<BankAccountView> withdraw(UUID playerId, BigDecimal amount) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(amount, "amount");
        if (repository == null) return persistenceFailure();
        if (economy == null || !economy.isMoneyAvailable()) return economyFailure();
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            return VaultResult.failure(VaultFailure.STORAGE_ERROR, "Amount must be positive.");
        }

        try {
            BankAccountRecord updated = repository.applyWithdrawal(playerId, amount);
            double walletAmount = amount.setScale(2, RoundingMode.HALF_UP).doubleValue();
            try {
                if (economy.deposit(playerId, walletAmount)) {
                    return VaultResult.success(toView(updated));
                }
                repository.applyDeposit(playerId, amount);
                return VaultResult.failure(VaultFailure.ECONOMY_UNAVAILABLE,
                    "Economy deposit failed; bank balance restored.");
            } catch (SQLException | RuntimeException e) {
                try {
                    repository.applyDeposit(playerId, amount);
                } catch (SQLException | RuntimeException compensationFailure) {
                    e.addSuppressed(compensationFailure);
                }
                return bankError(e);
            }
        } catch (InsufficientBankBalanceException e) {
            return VaultResult.failure(VaultFailure.INSUFFICIENT_FUNDS, e.getMessage());
        } catch (SQLException | RuntimeException e) {
            return bankError(e);
        }
    }

    @Override
    public VaultResult<BankAccountView> accrueForLogin(UUID playerId) {
        return accrueForLogin(playerId, BigDecimal.ZERO);
    }

    public VaultResult<BankAccountView> accrueForLogin(UUID playerId, BigDecimal additionalRate) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(additionalRate, "additionalRate");
        if (repository == null) return persistenceFailure();
        try {
            BankAccountRecord account = repository.getOrCreate(playerId);
            AccrualResult accrual = interestEngine.compute(account, additionalRate);
            BankAccountRecord updated = repository.applyAccrual(
                playerId,
                accrual.interest(),
                accrual.newStreakDays(),
                accrual.newRateModifier(),
                accrual.accrualDate()
            );
            return VaultResult.success(toView(updated));
        } catch (SQLException | RuntimeException e) {
            return bankError(e);
        }
    }

    @Override
    public List<String> purchasedUpgrades(UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        if (repository == null) return List.of();
        try {
            return repository.findPurchasedUpgrades(playerId);
        } catch (SQLException e) {
            return List.of();
        }
    }

    @Override
    public VaultResult<BankAccountView> recordUpgrade(UUID playerId, String upgradeId) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(upgradeId, "upgradeId");
        if (repository == null) return persistenceFailure();
        try {
            repository.recordUpgrade(playerId, upgradeId);
            return VaultResult.success(toView(repository.getOrCreate(playerId)));
        } catch (SQLException | RuntimeException e) {
            return bankError(e);
        }
    }

    @Override
    public VaultResult<BankAccountView> setBalanceCap(UUID playerId, BigDecimal cap) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(cap, "cap");
        if (repository == null) return persistenceFailure();
        try {
            return VaultResult.success(toView(repository.setBalanceCap(playerId, cap)));
        } catch (SQLException | RuntimeException e) {
            return bankError(e);
        }
    }

    @Override
    public VaultResult<BankAccountView> increaseBankCap(UUID playerId, BigDecimal delta) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(delta, "delta");
        if (repository == null) return persistenceFailure();
        try {
            return VaultResult.success(toView(repository.increaseBankCap(playerId, delta)));
        } catch (SQLException | RuntimeException e) {
            return bankError(e);
        }
    }

    private static BankAccountView toView(BankAccountRecord record) {
        BigDecimal effectiveRate = record.rateModifier(); // base rate added by caller if needed
        return new BankAccountView(
            record.playerId(),
            record.balance(),
            record.balanceCap(),
            effectiveRate,
            record.streakDays(),
            record.lastAccrualDate()
        );
    }

    private static BankAccountView defaultAccount(UUID playerId) {
        return new BankAccountView(
            playerId,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            0,
            Optional.empty()
        );
    }

    private static VaultResult<BankAccountView> persistenceFailure() {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, PERSISTENCE_NOT_INITIALIZED);
    }

    private static VaultResult<BankAccountView> economyFailure() {
        return VaultResult.failure(VaultFailure.ECONOMY_UNAVAILABLE, ECONOMY_UNAVAILABLE);
    }

    private static <T> VaultResult<T> bankError(Exception e) {
        return VaultResult.failure(VaultFailure.STORAGE_ERROR, e.getMessage());
    }
}
