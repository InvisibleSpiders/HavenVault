package dev.invisiblespiders.havenvault.plugin.persistence;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import javax.sql.DataSource;

public final class SchemaVersionRepository {
    private final DataSource dataSource;

    public SchemaVersionRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    public int currentVersion() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                 SELECT schema_version
                 FROM havenvault_schema_metadata
                 WHERE id = 1
                 """);
             ResultSet resultSet = statement.executeQuery()) {
            if (resultSet.next()) {
                return resultSet.getInt("schema_version");
            }
            return 0;
        }
    }
}
