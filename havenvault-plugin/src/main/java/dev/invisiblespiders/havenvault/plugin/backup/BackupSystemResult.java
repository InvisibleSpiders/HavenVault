package dev.invisiblespiders.havenvault.plugin.backup;

public record BackupSystemResult(String systemName, BackupStatus status, String errorMessage) {
    public static BackupSystemResult skipped(String systemName) {
        return new BackupSystemResult(systemName, BackupStatus.SKIPPED, null);
    }

    public static BackupSystemResult created(String systemName) {
        return new BackupSystemResult(systemName, BackupStatus.CREATED, null);
    }

    public static BackupSystemResult failed(String systemName, String errorMessage) {
        return new BackupSystemResult(systemName, BackupStatus.FAILED, errorMessage);
    }
}
