package dev.invisiblespiders.havenvault.plugin.backup;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.invisiblespiders.havenvault.plugin.persistence.bank.BankAccountRepository;
import dev.invisiblespiders.havenvault.plugin.persistence.bank.PurchasedUpgradeRecord;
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

public final class UpgradesBackupSystem implements BackupSystem {
    private static final Gson GSON = new GsonBuilder().create();

    private final BankAccountRepository repository;

    public UpgradesBackupSystem(BankAccountRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    @Override
    public String systemName() {
        return "upgrades";
    }

    @Override
    public void export(Path outputFile) throws IOException {
        List<PurchasedUpgradeRecord> upgrades;
        try {
            upgrades = repository.findAllPurchasedUpgrades();
        } catch (SQLException e) {
            throw new IOException("Failed to read purchased upgrades for backup: " + e.getMessage(), e);
        }

        try (GZIPOutputStream gzip = new GZIPOutputStream(Files.newOutputStream(outputFile));
             Writer writer = new OutputStreamWriter(gzip, StandardCharsets.UTF_8)) {
            GSON.toJson(toRows(upgrades), writer);
        }
    }

    private static List<Map<String, Object>> toRows(List<PurchasedUpgradeRecord> upgrades) {
        List<Map<String, Object>> rows = new ArrayList<>(upgrades.size());
        for (PurchasedUpgradeRecord upgrade : upgrades) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("playerId", upgrade.playerId().toString());
            row.put("upgradeId", upgrade.upgradeId());
            row.put("purchasedAt", upgrade.purchasedAt().toString());
            rows.add(row);
        }
        return rows;
    }
}
