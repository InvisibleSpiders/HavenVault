package dev.invisiblespiders.havenvault.plugin.upgrade;

import dev.invisiblespiders.haven.api.upgrade.UpgradeContext;
import dev.invisiblespiders.haven.api.upgrade.UpgradeEffect;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import java.math.BigDecimal;
import java.util.Objects;

public final class BankCapEffect implements UpgradeEffect {
    public static final String TYPE = "bank-cap";

    private final HavenVaultBankService bankService;
    private final BigDecimal amount;

    public BankCapEffect(HavenVaultBankService bankService, BigDecimal amount) {
        this.bankService = Objects.requireNonNull(bankService, "bankService");
        this.amount = Objects.requireNonNull(amount, "amount");
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("amount must be > 0");
        }
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void apply(UpgradeContext context) {
        requireSuccess(bankService.increaseBankCap(context.targetPlayerId(), amount));
    }

    @Override
    public void rollback(UpgradeContext context) {
        requireSuccess(bankService.increaseBankCap(context.targetPlayerId(), amount.negate()));
    }

    private static void requireSuccess(VaultResult<?> result) {
        if (!result.succeeded()) {
            throw new IllegalStateException(result.message());
        }
    }
}
