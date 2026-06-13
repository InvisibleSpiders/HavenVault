package dev.invisiblespiders.havenvault.plugin.dialog;

import static org.assertj.core.api.Assertions.assertThat;

import dev.invisiblespiders.havenvault.plugin.bank.MoneyFormatter;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRefundRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionType;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankHistoryEntry;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ServerBankAdminHistoryDialogTest {
    private static final UUID PLAYER_ID =
        UUID.fromString("00000000-0000-0000-0000-000000000909");

    @Test
    void historyVarsExposeRefundStatusAndMoneyPlaceholders() {
        ServerBankHistoryEntry entry = new ServerBankHistoryEntry(
            donation(),
            Optional.of(new ServerBankRefundRecord(7L, 8L, "Admin", "mistake", Instant.EPOCH))
        );

        var vars = ServerBankAdminHistoryDialog.historyVars(
            MoneyFormatter.from(new YamlConfiguration(), null),
            entry
        );

        assertThat(vars).containsEntry("transaction_id", "7");
        assertThat(vars).containsEntry("refund_transaction_id", "8");
        assertThat(vars).containsEntry("player", "SpiderFriend");
        assertThat(vars).containsEntry("amount", "25.00");
        assertThat(vars).containsEntry("amount_raw", "25.00");
        assertThat(vars).containsEntry("refund_status", "refunded");
    }

    @Test
    void refundableOnlyAllowsUnrefundedPlayerDonationRows() {
        assertThat(ServerBankAdminHistoryDialog.refundable(new ServerBankHistoryEntry(
            donation(), Optional.empty()
        ))).isTrue();
        assertThat(ServerBankAdminHistoryDialog.refundable(new ServerBankHistoryEntry(
            donation(), Optional.of(new ServerBankRefundRecord(7L, 8L, "Admin", "mistake", Instant.EPOCH))
        ))).isFalse();
        assertThat(ServerBankAdminHistoryDialog.refundable(new ServerBankHistoryEntry(
            adjustment(), Optional.empty()
        ))).isFalse();
    }

    private static ServerBankTransactionRecord donation() {
        return new ServerBankTransactionRecord(
            7L,
            ServerBankTransactionType.PLAYER_DONATION,
            new BigDecimal("25.00"),
            new BigDecimal("25.00"),
            Optional.of(PLAYER_ID),
            Optional.of("SpiderFriend"),
            Optional.empty(),
            Optional.of("donation"),
            Instant.EPOCH
        );
    }

    private static ServerBankTransactionRecord adjustment() {
        return new ServerBankTransactionRecord(
            9L,
            ServerBankTransactionType.ADMIN_ADJUSTMENT,
            new BigDecimal("5.00"),
            new BigDecimal("30.00"),
            Optional.empty(),
            Optional.empty(),
            Optional.of("Console"),
            Optional.of("seed"),
            Instant.EPOCH
        );
    }
}
