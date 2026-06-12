package dev.invisiblespiders.havenvault.plugin.backup;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionRecord;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.zip.GZIPOutputStream;

public final class ServerBankBackupSystem implements BackupSystem {

    private static final Gson GSON = new GsonBuilder().serializeNulls().create();
    private static final int RECENT_TRANSACTION_LIMIT = 100;

    private final ServerBankRepository repository;

    public ServerBankBackupSystem(ServerBankRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    @Override
    public String systemName() {
        return "server-bank";
    }

    @Override
    public void export(Path outputFile) throws IOException {
        ServerBankBalanceRecord balance;
        List<ServerBankTransactionRecord> transactions;
        try {
            balance = repository.balance();
            transactions = repository.recentTransactions(RECENT_TRANSACTION_LIMIT);
        } catch (SQLException e) {
            throw new IOException("Failed to read server-bank data for backup: " + e.getMessage(), e);
        }

        try (GZIPOutputStream gzip = new GZIPOutputStream(Files.newOutputStream(outputFile));
             Writer writer = new OutputStreamWriter(gzip, StandardCharsets.UTF_8)) {
            GSON.toJson(toBackup(balance, transactions), writer);
        }
    }

    private static Map<String, Object> toBackup(
        ServerBankBalanceRecord balance,
        List<ServerBankTransactionRecord> transactions
    ) {
        Map<String, Object> backup = new LinkedHashMap<>();
        backup.put("balance", money(balance.balance()));
        backup.put("updatedAt", balance.updatedAt().toString());
        backup.put("transactions", toRows(transactions));
        return backup;
    }

    private static List<Map<String, Object>> toRows(List<ServerBankTransactionRecord> transactions) {
        List<Map<String, Object>> rows = new ArrayList<>(transactions.size());
        for (ServerBankTransactionRecord transaction : transactions) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", transaction.id());
            row.put("type", transaction.type().name());
            row.put("amount", money(transaction.amount()));
            row.put("balanceAfter", money(transaction.balanceAfter()));
            row.put("playerId", transaction.playerId().map(Object::toString).orElse(null));
            row.put("playerName", transaction.playerName().orElse(null));
            row.put("actorName", transaction.actorName().orElse(null));
            row.put("reason", transaction.reason().orElse(null));
            row.put("createdAt", transaction.createdAt().toString());
            rows.add(row);
        }
        return rows;
    }

    private static String money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
    }
}
