package dev.invisiblespiders.havenvault.plugin.backup;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.invisiblespiders.havenvault.plugin.persistence.armory.ArmorySlotRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.armory.ArmorySlotRepository;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.zip.GZIPOutputStream;

public final class ArmoryBackupSystem implements BackupSystem {

    private static final Gson GSON = new GsonBuilder().create();

    private final ArmorySlotRepository repository;

    public ArmoryBackupSystem(ArmorySlotRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    @Override
    public String systemName() {
        return "armory";
    }

    @Override
    public void export(Path outputFile) throws IOException {
        List<ArmorySlotRecord> slots;
        try {
            slots = repository.findAllSlots();
        } catch (SQLException e) {
            throw new IOException("Failed to read armory slots for backup: " + e.getMessage(), e);
        }

        try (GZIPOutputStream gzip = new GZIPOutputStream(Files.newOutputStream(outputFile));
             Writer writer = new OutputStreamWriter(gzip, StandardCharsets.UTF_8)) {
            GSON.toJson(toRows(slots), writer);
        }
    }

    private static List<Map<String, Object>> toRows(List<ArmorySlotRecord> slots) {
        List<Map<String, Object>> rows = new ArrayList<>(slots.size());
        for (ArmorySlotRecord slot : slots) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("playerId", slot.playerId().toString());
            row.put("slotIndex", slot.slotIndex());
            row.put("name", slot.name());
            row.put("occupied", slot.occupied());
            row.put("itemsBlob", slot.itemsBlob()
                .map(blob -> Base64.getEncoder().encodeToString(blob))
                .orElse(null));
            rows.add(row);
        }
        return rows;
    }
}
