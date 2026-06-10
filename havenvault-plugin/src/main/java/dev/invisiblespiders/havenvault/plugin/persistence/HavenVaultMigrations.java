package dev.invisiblespiders.havenvault.plugin.persistence;

import dev.invisiblespiders.haven.api.service.HavenDataSource;
import java.sql.SQLException;
import java.util.Objects;
import org.bukkit.plugin.Plugin;

public final class HavenVaultMigrations {
    public static final String PLUGIN_ID = "havenvault";
    public static final String LOCATION = "db/havenvault";

    private HavenVaultMigrations() {
    }

    public static void register(HavenDataSource dataSource, Plugin plugin) throws SQLException {
        Objects.requireNonNull(dataSource, "dataSource")
            .registerMigrations(
                PLUGIN_ID,
                LOCATION,
                Objects.requireNonNull(plugin, "plugin").getClass().getClassLoader()
            );
    }
}
