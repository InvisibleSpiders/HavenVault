package dev.invisiblespiders.havenvault.plugin.backup;

import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;

public final class UpgradesBackupSystem implements BackupSystem {

    @Override
    public String systemName() {
        return "upgrades";
    }

    @Override
    public void export(Path outputFile) throws IOException {
        try (GZIPOutputStream gzip = new GZIPOutputStream(Files.newOutputStream(outputFile));
             Writer writer = new OutputStreamWriter(gzip, StandardCharsets.UTF_8)) {
            writer.write("[]");
        }
    }
}
