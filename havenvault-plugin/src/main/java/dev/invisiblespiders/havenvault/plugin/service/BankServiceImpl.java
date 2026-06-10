package dev.invisiblespiders.havenvault.plugin.service;

import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public final class BankServiceImpl implements HavenVaultBankService {
    private static final LocalDate DEFAULT_LAST_ACCRUAL_DATE = LocalDate.of(1970, 1, 1);
    private static final String ECONOMY_NOT_INITIALIZED =
        "HavenCore economy is not initialized.";

    @Override
    public BankAccountView account(UUID playerId) {
        return defaultAccount(playerId);
    }

    @Override
    public VaultResult<BankAccountView> deposit(UUID playerId, BigDecimal amount) {
        return economyFailure();
    }

    @Override
    public VaultResult<BankAccountView> withdraw(UUID playerId, BigDecimal amount) {
        return economyFailure();
    }

    @Override
    public VaultResult<BankAccountView> accrueForLogin(UUID playerId) {
        return VaultResult.success(defaultAccount(playerId));
    }

    private static BankAccountView defaultAccount(UUID playerId) {
        return new BankAccountView(
            playerId,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            0,
            DEFAULT_LAST_ACCRUAL_DATE
        );
    }

    private static VaultResult<BankAccountView> economyFailure() {
        return VaultResult.failure(VaultFailure.ECONOMY_UNAVAILABLE, ECONOMY_NOT_INITIALIZED);
    }
}
