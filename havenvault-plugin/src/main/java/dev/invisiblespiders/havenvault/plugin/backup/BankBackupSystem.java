package dev.invisiblespiders.havenvault.plugin.backup;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.invisiblespiders.havenvault.plugin.persistence.bank.BankAccountRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.bank.BankAccountRepository;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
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

public final class BankBackupSystem implements BackupSystem {

    private static final Gson GSON = new GsonBuilder().create();

    private final BankAccountRepository repository;

    public BankBackupSystem(BankAccountRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    @Override
    public String systemName() {
        return "bank";
    }

    @Override
    public void export(Path outputFile) throws IOException {
        List<BankAccountRecord> accounts;
        try {
            accounts = repository.findAllAccounts();
        } catch (SQLException e) {
            throw new IOException("Failed to read bank accounts for backup: " + e.getMessage(), e);
        }

        try (GZIPOutputStream gzip = new GZIPOutputStream(Files.newOutputStream(outputFile));
             Writer writer = new OutputStreamWriter(gzip, StandardCharsets.UTF_8)) {
            GSON.toJson(toRows(accounts), writer);
        }
    }

    private static List<Map<String, Object>> toRows(List<BankAccountRecord> accounts) {
        List<Map<String, Object>> rows = new ArrayList<>(accounts.size());
        for (BankAccountRecord acc : accounts) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("playerId", acc.playerId().toString());
            row.put("balance", acc.balance().toPlainString());
            row.put("balanceCap", acc.balanceCap().toPlainString());
            row.put("streakDays", acc.streakDays());
            row.put("rateModifier", acc.rateModifier().toPlainString());
            row.put("lastAccrualDate", acc.lastAccrualDate().map(Object::toString).orElse(null));
            rows.add(row);
        }
        return rows;
    }
}
