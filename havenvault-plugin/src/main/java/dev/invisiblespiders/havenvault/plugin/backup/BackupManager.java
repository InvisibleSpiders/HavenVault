package dev.invisiblespiders.havenvault.plugin.backup;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

public final class BackupManager {
    private static final String BACKUP_FILE_SUFFIX = ".json.gz";

    private final List<BackupSystem> systems;
    private final Path backupRoot;
    private final int retainDays;
    private final Clock clock;

    public BackupManager(List<BackupSystem> systems, Path backupRoot, int retainDays, Clock clock) {
        this.systems = List.copyOf(Objects.requireNonNull(systems, "systems"));
        this.backupRoot = Objects.requireNonNull(backupRoot, "backupRoot");
        this.retainDays = retainDays;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public List<BackupSystemResult> runScheduledBackup() {
        return createBackupsForDate(LocalDate.now(clock), false);
    }

    public List<BackupSystemResult> runManualBackup() {
        return createBackupsForDate(LocalDate.now(clock), true);
    }

    public Map<String, List<String>> listBackups() throws IOException {
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (BackupSystem system : systems) {
            result.put(system.systemName(), listSystemBackups(system.systemName()));
        }
        return result;
    }

    private List<BackupSystemResult> createBackupsForDate(LocalDate date, boolean overwrite) {
        List<BackupSystemResult> results = new ArrayList<>();
        for (BackupSystem system : systems) {
            results.add(createSystemBackup(system, date, overwrite));
        }
        return results;
    }

    private BackupSystemResult createSystemBackup(BackupSystem system, LocalDate date, boolean overwrite) {
        Path systemDir = backupRoot.resolve(system.systemName());
        Path outputFile = systemDir.resolve(date + BACKUP_FILE_SUFFIX);

        if (!overwrite && Files.exists(outputFile)) {
            return BackupSystemResult.skipped(system.systemName());
        }

        try {
            Files.createDirectories(systemDir);
            system.export(outputFile);
        } catch (IOException e) {
            return BackupSystemResult.failed(system.systemName(), e.getMessage());
        }

        try {
            pruneOldBackups(systemDir, date);
        } catch (IOException ignored) {
            // Prune is best-effort; backup succeeded regardless.
        }

        return BackupSystemResult.created(system.systemName());
    }

    private List<String> listSystemBackups(String systemName) throws IOException {
        Path systemDir = backupRoot.resolve(systemName);
        if (!Files.isDirectory(systemDir)) {
            return List.of();
        }
        try (Stream<Path> paths = Files.list(systemDir)) {
            return paths
                .filter(p -> p.getFileName().toString().endsWith(BACKUP_FILE_SUFFIX))
                .map(p -> p.getFileName().toString())
                .sorted()
                .toList();
        }
    }

    private void pruneOldBackups(Path systemDir, LocalDate referenceDate) throws IOException {
        if (!Files.isDirectory(systemDir)) {
            return;
        }
        LocalDate cutoff = referenceDate.minusDays(retainDays);
        List<Path> toDelete;
        try (Stream<Path> paths = Files.list(systemDir)) {
            toDelete = paths
                .filter(p -> p.getFileName().toString().endsWith(BACKUP_FILE_SUFFIX))
                .filter(p -> isBeforeCutoff(p.getFileName().toString(), cutoff))
                .toList();
        }
        for (Path p : toDelete) {
            Files.delete(p);
        }
    }

    private static boolean isBeforeCutoff(String fileName, LocalDate cutoff) {
        try {
            String datePart = fileName.substring(0, fileName.length() - BACKUP_FILE_SUFFIX.length());
            return LocalDate.parse(datePart).isBefore(cutoff);
        } catch (DateTimeParseException ignored) {
            return false;
        }
    }
}
