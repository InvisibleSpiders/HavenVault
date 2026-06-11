package dev.invisiblespiders.havenvault.plugin.menu;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeDefinition;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRequirement;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class BankMenu {

    static final int INVENTORY_SIZE = 54;
    static final int ACCOUNT_INFO_SLOT = 4;
    static final int STREAK_INFO_SLOT = 13;

    // 27 upgrade slots across rows 2-4 (slots 18-44, skipping column borders)
    static final int[] UPGRADE_SLOTS = {
        19, 20, 21, 22, 23, 24, 25,
        28, 29, 30, 31, 32, 33, 34,
        37, 38, 39, 40, 41, 42, 43
    };

    static final int CLOSE_SLOT = 49;

    private BankMenu() {}

    public static void open(
        Player player,
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        UpgradeRegistry upgradeRegistry
    ) {
        BankAccountView account = bankService.account(player.getUniqueId());
        List<String> purchased = bankService.purchasedUpgrades(player.getUniqueId());

        BankMenuHolder holder = new BankMenuHolder(player.getUniqueId());
        Inventory inventory = Bukkit.createInventory(holder, INVENTORY_SIZE, "§6Bank");
        holder.setInventory(inventory);

        for (int i = 0; i < INVENTORY_SIZE; i++) {
            inventory.setItem(i, buildFiller());
        }

        inventory.setItem(ACCOUNT_INFO_SLOT, buildAccountItem(account));
        inventory.setItem(STREAK_INFO_SLOT, buildStreakItem(account));
        inventory.setItem(CLOSE_SLOT, buildCloseItem());

        List<UpgradeDefinition> upgrades = upgradeRegistry.all();
        for (int i = 0; i < Math.min(upgrades.size(), UPGRADE_SLOTS.length); i++) {
            UpgradeDefinition def = upgrades.get(i);
            boolean alreadyOwned = purchased.contains(def.id());
            inventory.setItem(UPGRADE_SLOTS[i],
                buildUpgradeItem(def, alreadyOwned, player, economy));
        }

        player.openInventory(inventory);
    }

    static ItemStack buildAccountItem(BankAccountView account) {
        ItemStack item = new ItemStack(Material.EMERALD);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§a§lBank Account");
            BigDecimal rate = account.currentInterestRate();
            List<String> lore = new ArrayList<>();
            lore.add("§7Balance: §f" + account.balance().toPlainString());
            lore.add("§7Cap: §f" + account.balanceCap().toPlainString());
            lore.add("§7Daily rate: §f" + rate.multiply(BigDecimal.valueOf(100))
                .stripTrailingZeros().toPlainString() + "%");
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    static ItemStack buildStreakItem(BankAccountView account) {
        ItemStack item = new ItemStack(Material.CLOCK);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§e§lLogin Streak");
            List<String> lore = new ArrayList<>();
            lore.add("§7Streak: §f" + account.streakDays() + " day"
                + (account.streakDays() == 1 ? "" : "s"));
            account.lastAccrualDate().ifPresentOrElse(
                d -> lore.add("§7Last accrual: §f" + d),
                () -> lore.add("§7No accrual yet"));
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    static ItemStack buildUpgradeItem(
        UpgradeDefinition def,
        boolean purchased,
        Player player,
        HavenEconomyService economy
    ) {
        Material mat = purchased ? Material.LIME_WOOL : Material.YELLOW_WOOL;
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName((purchased ? "§a" : "§e") + def.displayName());
            List<String> lore = new ArrayList<>();
            if (!def.description().isEmpty()) lore.add("§7" + def.description());
            if (purchased) {
                lore.add("");
                lore.add("§a§lPurchased");
            } else {
                if (!def.requirements().isEmpty()) {
                    lore.add("");
                    lore.add("§7Requirements:");
                    for (UpgradeRequirement req : def.requirements()) {
                        boolean met = req.isMet(player, economy);
                        lore.add((met ? "§a✔ " : "§c✘ ") + req.describe());
                    }
                }
                lore.add("");
                lore.add("§eClick to purchase");
            }
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    static ItemStack buildFiller() {
        ItemStack item = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(" ");
            item.setItemMeta(meta);
        }
        return item;
    }

    private static ItemStack buildCloseItem() {
        ItemStack item = new ItemStack(Material.BARRIER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§cClose");
            item.setItemMeta(meta);
        }
        return item;
    }
}
