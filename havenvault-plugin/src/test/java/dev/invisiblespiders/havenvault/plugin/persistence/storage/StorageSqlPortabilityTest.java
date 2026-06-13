package dev.invisiblespiders.havenvault.plugin.persistence.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class StorageSqlPortabilityTest {
    private static final Path MIGRATIONS_ROOT = Path.of("src/main/resources/db/havenvault");
    private static final Path MIGRATIONS_INDEX = MIGRATIONS_ROOT.resolve("migrations.index");
    private static final Path V2_MIGRATION = MIGRATIONS_ROOT.resolve("V2__storage_foundation.sql");

    @Test
    void migrationsIndexListsFoundationThenStorageFoundation() throws IOException {
        String migrationIndex = Files.readString(MIGRATIONS_INDEX);

        assertThat(migrationIndex.lines())
            .containsExactly(
                "V1__foundation.sql",
                "V2__storage_foundation.sql",
                "V3__bank_foundation.sql",
                "V4__armory_foundation.sql",
                "V5__server_bank_foundation.sql",
                "V6__server_bank_refunds.sql",
                "V7__server_bank_voting.sql"
            );
    }

    @Test
    void storageFoundationMigrationDefinesPortableStorageSlotSchema() throws IOException {
        assertThat(V2_MIGRATION).isRegularFile();

        String migration = Files.readString(V2_MIGRATION);

        assertThat(migration).contains("CREATE TABLE IF NOT EXISTS havenvault_storage_slots");
        assertThat(migration).contains("player_id VARCHAR(36) NOT NULL");
        assertThat(migration).contains("slot_index INTEGER NOT NULL");
        assertThat(migration).contains("capacity_limit BIGINT NULL");
        assertThat(migration).contains("unlimited_capacity BOOLEAN NOT NULL DEFAULT FALSE");
        assertThat(migration).contains("item_fingerprint VARCHAR(128) NULL");
        assertThat(migration).contains("item_blob LONGBLOB NULL");
        assertThat(migration).contains("quantity BIGINT NOT NULL DEFAULT 0");
        assertThat(migration).contains("created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP");
        assertThat(migration).contains("updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP");
        assertThat(migration).contains("PRIMARY KEY (player_id, slot_index)");
    }

    @Test
    void storageFoundationMigrationAvoidsDialectSpecificUpsertAndIndexSyntax() throws IOException {
        assertThat(V2_MIGRATION).isRegularFile();

        String migration = Files.readString(V2_MIGRATION).toUpperCase(Locale.ROOT);

        assertThat(migration).doesNotContain("ON CONFLICT");
        assertThat(migration).doesNotContain("ON DUPLICATE KEY");
        assertThat(migration).doesNotContain("RETURNING");
        assertThat(migration).doesNotContain("CREATE INDEX IF NOT EXISTS");
    }
}
