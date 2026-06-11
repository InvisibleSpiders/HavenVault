package dev.invisiblespiders.havenvault.plugin.storage;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;

public final class ItemBlacklist {

    private final Set<Material> blacklisted;

    public ItemBlacklist(FileConfiguration config, Logger logger) {
        List<String> names = config.getStringList("storage.blacklist.default");
        Set<Material> materials = EnumSet.noneOf(Material.class);
        for (String name : names) {
            Material m = Material.matchMaterial(name);
            if (m != null) {
                materials.add(m);
            } else {
                logger.warning("Unknown material in storage blacklist: " + name);
            }
        }
        this.blacklisted = Collections.unmodifiableSet(materials);
    }

    public boolean isBlacklisted(Material material) {
        return blacklisted.contains(material);
    }
}
