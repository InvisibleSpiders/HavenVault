package dev.invisiblespiders.havenvault.plugin.menu;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeDefinition;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeEffect;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRequirement;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;

public final class BankMenuListener implements Listener {

    private final HavenVaultBankService bankService;
    private final HavenVaultStorageService storageService;
    private final HavenEconomyService economy;
    private final UpgradeRegistry upgradeRegistry;

    public BankMenuListener(
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        UpgradeRegistry upgradeRegistry
    ) {
        this.bankService = Objects.requireNonNull(bankService, "bankService");
        this.storageService = Objects.requireNonNull(storageService, "storageService");
        this.economy = economy; // nullable — economy may be unavailable
        this.upgradeRegistry = Objects.requireNonNull(upgradeRegistry, "upgradeRegistry");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof BankMenuHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!player.getUniqueId().equals(holder.playerId())) return;

        int slot = event.getRawSlot();
        if (slot < 0 || slot >= BankMenu.INVENTORY_SIZE) return;

        if (slot == BankMenu.CLOSE_SLOT) {
            player.closeInventory();
            return;
        }

        int upgradeIndex = Arrays.binarySearch(BankMenu.UPGRADE_SLOTS, slot);
        // binarySearch only works on sorted arrays — UPGRADE_SLOTS is sorted, but let's use indexOf
        upgradeIndex = -1;
        for (int i = 0; i < BankMenu.UPGRADE_SLOTS.length; i++) {
            if (BankMenu.UPGRADE_SLOTS[i] == slot) { upgradeIndex = i; break; }
        }
        if (upgradeIndex < 0) return;

        List<UpgradeDefinition> upgrades = upgradeRegistry.all();
        if (upgradeIndex >= upgrades.size()) return;

        UpgradeDefinition def = upgrades.get(upgradeIndex);
        handleUpgradePurchase(player, def);

        // Refresh menu
        BankMenu.open(player, bankService, storageService, economy, upgradeRegistry);
    }

    private void handleUpgradePurchase(Player player, UpgradeDefinition def) {
        UUID playerId = player.getUniqueId();

        if (bankService.purchasedUpgrades(playerId).contains(def.id())) {
            player.sendMessage("§cYou already own " + def.displayName() + ".");
            return;
        }

        for (UpgradeRequirement req : def.requirements()) {
            if (!req.isMet(player, economy)) {
                player.sendMessage("§cYou do not meet the requirements: " + req.describe());
                return;
            }
        }

        for (UpgradeRequirement req : def.requirements()) {
            req.consume(player, economy);
        }

        for (UpgradeEffect effect : def.effects()) {
            effect.apply(playerId, bankService, storageService);
        }

        VaultResult<?> record = bankService.recordUpgrade(playerId, def.id());
        if (record.succeeded()) {
            player.sendMessage("§aUpgrade purchased: " + def.displayName());
        } else {
            player.sendMessage("§cFailed to record upgrade: " + record.message());
        }
    }
}
