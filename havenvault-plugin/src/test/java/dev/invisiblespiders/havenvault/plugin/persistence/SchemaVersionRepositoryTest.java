package dev.invisiblespiders.havenvault.plugin.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;
import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SchemaVersionRepositoryTest {
    @TempDir
    private Path tempDir;

    @Test
    void foundationMigrationDoesNotDowngradeExistingMetadataRows() throws IOException {
        String migration = Files.readString(
            Path.of("src/main/resources/db/havenvault/V1__foundation.sql")
        );

        assertThat(migration).contains("ON CONFLICT(id) DO NOTHING");
        assertThat(migration).doesNotContain("schema_version = excluded.schema_version");
    }

    @Test
    void currentVersionReturnsZeroWhenMetadataRowIsMissing() throws SQLException {
        DataSource dataSource = new DriverManagerDataSource(sqliteUrl("missing-row.db"));
        createMetadataTable(dataSource);

        SchemaVersionRepository repository = new SchemaVersionRepository(dataSource);

        assertThat(repository.currentVersion()).isZero();
    }

    @Test
    void currentVersionReturnsSingletonMetadataVersion() throws SQLException {
        DataSource dataSource = new DriverManagerDataSource(sqliteUrl("version-row.db"));
        createMetadataTable(dataSource);
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                INSERT INTO havenvault_schema_metadata (id, schema_version)
                VALUES (1, 1)
                """);
        }

        SchemaVersionRepository repository = new SchemaVersionRepository(dataSource);

        assertThat(repository.currentVersion()).isEqualTo(1);
    }

    private static void createMetadataTable(DataSource dataSource) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                CREATE TABLE havenvault_schema_metadata (
                    id INTEGER PRIMARY KEY CHECK (id = 1),
                    schema_version INTEGER NOT NULL,
                    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);
        }
    }

    private String sqliteUrl(String fileName) {
        return "jdbc:sqlite:" + tempDir.resolve(fileName);
    }
}
