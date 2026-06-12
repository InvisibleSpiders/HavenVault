package dev.invisiblespiders.havenvault.plugin.armory;

import java.util.Optional;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;

public final class ArmoryItemValidator {

    private final boolean rejectUnsafeEnchantments;
    private final boolean rejectDamagedItems;

    public ArmoryItemValidator(boolean rejectUnsafeEnchantments, boolean rejectDamagedItems) {
        this.rejectUnsafeEnchantments = rejectUnsafeEnchantments;
        this.rejectDamagedItems = rejectDamagedItems;
    }

    public static ArmoryItemValidator from(FileConfiguration config) {
        return new ArmoryItemValidator(
            config.getBoolean("armory.reject-unsafe-enchantments", true),
            config.getBoolean("armory.reject-damaged-items", false)
        );
    }

    public Optional<String> validate(ItemStack[] equipment) {
        for (ItemStack item : equipment) {
            if (item == null || item.getType() == Material.AIR) continue;
            if (rejectUnsafeEnchantments) {
                Optional<String> enchantError = checkUnsafeEnchantments(item);
                if (enchantError.isPresent()) return enchantError;
            }
            if (rejectDamagedItems && isDamaged(item)) {
                return Optional.of("Item is damaged: " + item.getType().name().toLowerCase().replace('_', ' '));
            }
        }
        return Optional.empty();
    }

    private static Optional<String> checkUnsafeEnchantments(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return Optional.empty();
        for (var entry : meta.getEnchants().entrySet()) {
            if (entry.getValue() > entry.getKey().getMaxLevel()) {
                return Optional.of("Unsafe enchantment level on "
                    + item.getType().name().toLowerCase().replace('_', ' '));
            }
        }
        return Optional.empty();
    }

    private static boolean isDamaged(ItemStack item) {
        if (!(item.getItemMeta() instanceof Damageable damageable)) return false;
        return damageable.hasDamage() && damageable.getDamage() > 0;
    }
}
