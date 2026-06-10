package dev.invisiblespiders.havenvault.api.service;

import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import java.math.BigDecimal;
import java.util.UUID;

public interface HavenVaultBankService {
    BankAccountView account(UUID playerId);

    VaultResult<BankAccountView> deposit(UUID playerId, BigDecimal amount);

    VaultResult<BankAccountView> withdraw(UUID playerId, BigDecimal amount);

    VaultResult<BankAccountView> accrueForLogin(UUID playerId);
}
