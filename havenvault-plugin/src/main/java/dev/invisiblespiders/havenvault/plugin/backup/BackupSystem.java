package dev.invisiblespiders.havenvault.plugin.backup;

import java.io.IOException;
import java.nio.file.Path;

public interface BackupSystem {
    String systemName();

    void export(Path outputFile) throws IOException;
}
