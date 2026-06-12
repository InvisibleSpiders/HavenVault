package dev.invisiblespiders.havenvault.plugin.backup;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.invisiblespiders.havenvault.api.model.Capacity;
import dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.storage.StorageSlotRepository;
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

public final class StorageBackupSystem implements BackupSystem {
    private static final Gson GSON = new GsonBuilder().create();

    private final StorageSlotRepository repository;

    public StorageBackupSystem(StorageSlotRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    @Override
    public String systemName() {
        return "storage";
    }

    @Override
    public void export(Path outputFile) throws IOException {
        List<StorageSlotRecord> slots;
        try {
            slots = repository.findAllSlots();
        } catch (SQLException e) {
            throw new IOException("Failed to read storage slots for backup: " + e.getMessage(), e);
        }

        try (GZIPOutputStream gzip = new GZIPOutputStream(Files.newOutputStream(outputFile));
             Writer writer = new OutputStreamWriter(gzip, StandardCharsets.UTF_8)) {
            GSON.toJson(toRows(slots), writer);
        }
    }

    private static List<Map<String, Object>> toRows(List<StorageSlotRecord> slots) {
        List<Map<String, Object>> rows = new ArrayList<>(slots.size());
        for (StorageSlotRecord slot : slots) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("playerId", slot.playerId().toString());
            row.put("slotIndex", slot.slotIndex());
            row.put("itemFingerprint", slot.itemFingerprint().orElse(null));
            row.put("itemBlob", slot.itemBlob()
                .map(blob -> Base64.getEncoder().encodeToString(blob))
                .orElse(null));
            row.put("quantity", slot.quantity());
            row.put("capacity", capacityRow(slot.capacity()));
            rows.add(row);
        }
        return rows;
    }

    private static Map<String, Object> capacityRow(Capacity capacity) {
        Map<String, Object> cap = new LinkedHashMap<>();
        if (capacity.isUnlimited()) {
            cap.put("unlimited", true);
        } else {
            cap.put("unlimited", false);
            cap.put("limit", capacity.limit().getAsLong());
        }
        return cap;
    }
}
