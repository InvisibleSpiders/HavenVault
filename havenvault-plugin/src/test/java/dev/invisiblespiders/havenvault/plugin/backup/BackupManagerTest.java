package dev.invisiblespiders.havenvault.plugin.backup;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BackupManagerTest {

    @TempDir
    Path tempDir;

    private BackupManager managerForDate(LocalDate date, int retainDays, BackupSystem... systems) {
        Clock clock = Clock.fixed(date.atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC);
        return new BackupManager(List.of(systems), tempDir, retainDays, clock);
    }

    private BackupSystem stubSystem(String name) {
        return new BackupSystem() {
            @Override public String systemName() { return name; }
            @Override public void export(Path outputFile) throws IOException {
                Files.writeString(outputFile, "[]");
            }
        };
    }

    private BackupSystem failingSystem(String name) {
        return new BackupSystem() {
            @Override public String systemName() { return name; }
            @Override public void export(Path outputFile) throws IOException {
                throw new IOException("simulated failure");
            }
        };
    }

    @Test
    void scheduledBackupCreatesFileForEachSystem() {
        LocalDate today = LocalDate.of(2026, 6, 10);
        BackupManager manager = managerForDate(today, 14, stubSystem("storage"), stubSystem("bank"));

        List<BackupSystemResult> results = manager.runScheduledBackup();

        assertThat(results).hasSize(2);
        assertThat(results).allMatch(r -> r.status() == BackupStatus.CREATED);
        assertThat(tempDir.resolve("storage").resolve("2026-06-10.json.gz")).exists();
        assertThat(tempDir.resolve("bank").resolve("2026-06-10.json.gz")).exists();
    }

    @Test
    void scheduledBackupSkipsWhenFileAlreadyExists() throws IOException {
        LocalDate today = LocalDate.of(2026, 6, 10);
        Path systemDir = tempDir.resolve("storage");
        Files.createDirectories(systemDir);
        Files.writeString(systemDir.resolve("2026-06-10.json.gz"), "existing");

        BackupManager manager = managerForDate(today, 14, stubSystem("storage"));
        List<BackupSystemResult> results = manager.runScheduledBackup();

        assertThat(results).hasSize(1);
        assertThat(results.getFirst().status()).isEqualTo(BackupStatus.SKIPPED);
        assertThat(Files.readString(systemDir.resolve("2026-06-10.json.gz"))).isEqualTo("existing");
    }

    @Test
    void manualBackupOverwritesExistingFile() throws IOException {
        LocalDate today = LocalDate.of(2026, 6, 10);
        Path systemDir = tempDir.resolve("storage");
        Files.createDirectories(systemDir);
        Files.writeString(systemDir.resolve("2026-06-10.json.gz"), "old");

        BackupManager manager = managerForDate(today, 14, stubSystem("storage"));
        List<BackupSystemResult> results = manager.runManualBackup();

        assertThat(results.getFirst().status()).isEqualTo(BackupStatus.CREATED);
        assertThat(Files.readString(systemDir.resolve("2026-06-10.json.gz"))).isEqualTo("[]");
    }

    @Test
    void failedSystemDoesNotStopOtherSystems() {
        LocalDate today = LocalDate.of(2026, 6, 10);
        BackupManager manager = managerForDate(today, 14, failingSystem("storage"), stubSystem("bank"));

        List<BackupSystemResult> results = manager.runScheduledBackup();

        assertThat(results.get(0).status()).isEqualTo(BackupStatus.FAILED);
        assertThat(results.get(1).status()).isEqualTo(BackupStatus.CREATED);
        assertThat(tempDir.resolve("bank").resolve("2026-06-10.json.gz")).exists();
    }

    @Test
    void pruneRemovesFilesOlderThanRetainDays() throws IOException {
        LocalDate today = LocalDate.of(2026, 6, 10);
        Path systemDir = tempDir.resolve("storage");
        Files.createDirectories(systemDir);
        // 15 days old — outside 14-day window
        Files.writeString(systemDir.resolve("2026-05-26.json.gz"), "old");
        // 13 days old — inside window
        Files.writeString(systemDir.resolve("2026-05-28.json.gz"), "recent");

        BackupManager manager = managerForDate(today, 14, stubSystem("storage"));
        manager.runScheduledBackup();

        assertThat(systemDir.resolve("2026-05-26.json.gz")).doesNotExist();
        assertThat(systemDir.resolve("2026-05-28.json.gz")).exists();
    }

    @Test
    void pruneDoesNotRunAfterFailedBackup() throws IOException {
        LocalDate today = LocalDate.of(2026, 6, 10);
        Path systemDir = tempDir.resolve("storage");
        Files.createDirectories(systemDir);
        Files.writeString(systemDir.resolve("2026-05-26.json.gz"), "old");

        BackupManager manager = managerForDate(today, 14, failingSystem("storage"));
        manager.runScheduledBackup();

        assertThat(systemDir.resolve("2026-05-26.json.gz")).exists();
    }

    @Test
    void listBackupsReturnsSortedFileNames() throws IOException {
        LocalDate today = LocalDate.of(2026, 6, 10);
        Path systemDir = tempDir.resolve("storage");
        Files.createDirectories(systemDir);
        Files.writeString(systemDir.resolve("2026-06-10.json.gz"), "c");
        Files.writeString(systemDir.resolve("2026-06-08.json.gz"), "a");
        Files.writeString(systemDir.resolve("2026-06-09.json.gz"), "b");

        BackupManager manager = managerForDate(today, 14, stubSystem("storage"));
        Map<String, List<String>> backups = manager.listBackups();

        assertThat(backups.get("storage")).containsExactly(
            "2026-06-08.json.gz",
            "2026-06-09.json.gz",
            "2026-06-10.json.gz"
        );
    }

    @Test
    void listBackupsReturnsEmptyListForMissingDirectory() throws IOException {
        LocalDate today = LocalDate.of(2026, 6, 10);
        BackupManager manager = managerForDate(today, 14, stubSystem("storage"));

        Map<String, List<String>> backups = manager.listBackups();

        assertThat(backups.get("storage")).isEmpty();
    }
}
