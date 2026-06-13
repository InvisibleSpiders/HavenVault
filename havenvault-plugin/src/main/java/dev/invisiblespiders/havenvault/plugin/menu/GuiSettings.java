package dev.invisiblespiders.havenvault.plugin.menu;

import dev.invisiblespiders.havenvault.plugin.text.TextFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class GuiSettings {

    public final StorageGui storage;
    public final ArmoryGui armory;
    public final BankDialogSettings bankDialog;
    public final ServerBankDialogSettings serverBankDialog;
    public final VaultDialogSettings vaultDialog;

    private GuiSettings(
        StorageGui storage,
        ArmoryGui armory,
        BankDialogSettings bankDialog,
        ServerBankDialogSettings serverBankDialog,
        VaultDialogSettings vaultDialog
    ) {
        this.storage = storage;
        this.armory = armory;
        this.bankDialog = bankDialog;
        this.serverBankDialog = serverBankDialog;
        this.vaultDialog = vaultDialog;
    }

    public static GuiSettings from(FileConfiguration config) {
        return from(config, new TextFormatter());
    }

    public static GuiSettings from(FileConfiguration config, TextFormatter formatter) {
        ConfigurationSection gui = config.getConfigurationSection("gui");
        ConfigurationSection storageSec = gui != null ? gui.getConfigurationSection("storage") : null;
        ConfigurationSection armorySec = gui != null ? gui.getConfigurationSection("armory") : null;
        ConfigurationSection dialogsSec = gui != null ? gui.getConfigurationSection("dialogs") : null;
        ConfigurationSection bankSec = dialogsSec != null ? dialogsSec.getConfigurationSection("bank") : null;
        ConfigurationSection serverBankSec = dialogsSec != null ? dialogsSec.getConfigurationSection("server-bank") : null;
        ConfigurationSection vaultSec = dialogsSec != null ? dialogsSec.getConfigurationSection("vault") : null;
        return new GuiSettings(
            StorageGui.from(storageSec, formatter),
            ArmoryGui.from(armorySec, formatter),
            BankDialogSettings.from(bankSec, formatter),
            ServerBankDialogSettings.from(serverBankSec, formatter),
            VaultDialogSettings.from(vaultSec, formatter)
        );
    }

    public record ButtonConfig(
        Material material,
        String name,
        List<String> lore,
        int customModelData,
        boolean glow,
        boolean hideTooltip,
        Set<ItemFlag> itemFlags,
        TextFormatter formatter
    ) {

        public static ButtonConfig from(
            ConfigurationSection sec,
            Material defMat,
            String defName,
            List<String> defLore,
            TextFormatter formatter
        ) {
            if (sec == null) {
                return new ButtonConfig(defMat, defName, defLore, 0, false, false, Set.of(), formatter);
            }
            Material mat = Material.matchMaterial(sec.getString("material", defMat.name()));
            if (mat == null) mat = defMat;
            List<String> cfgLore = sec.getStringList("lore");
            Set<ItemFlag> flags = sec.getStringList("item-flags").stream()
                .map(s -> {
                    try {
                        return ItemFlag.valueOf(s.toUpperCase());
                    } catch (IllegalArgumentException e) {
                        return null;
                    }
                })
                .filter(f -> f != null)
                .collect(Collectors.toUnmodifiableSet());
            return new ButtonConfig(
                mat,
                sec.getString("name", defName),
                cfgLore.isEmpty() ? defLore : cfgLore,
                sec.getInt("custom-model-data", 0),
                sec.getBoolean("glow", false),
                sec.getBoolean("hide-tooltip", false),
                flags,
                formatter
            );
        }

        public ItemStack build() {
            return build(null, Map.of());
        }

        public ItemStack build(Player viewer) {
            return build(viewer, Map.of());
        }

        public ItemStack build(Map<String, String> vars) {
            return build(null, vars);
        }

        public ItemStack build(Player viewer, Map<String, String> vars) {
            return buildWith(viewer, material, vars);
        }

        public ItemStack buildWith(Material overrideMaterial, Map<String, String> vars) {
            return buildWith(null, overrideMaterial, vars);
        }

        public ItemStack buildWith(Player viewer, Material overrideMaterial, Map<String, String> vars) {
            ItemStack item = new ItemStack(overrideMaterial);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(renderName(viewer, vars));
                List<String> resolved = lore.stream()
                    .map(line -> formatter.render(viewer, line, vars))
                    .toList();
                if (!resolved.isEmpty()) meta.setLore(resolved);
                if (customModelData > 0) meta.setCustomModelData(customModelData);
                if (glow) meta.setEnchantmentGlintOverride(true);
                if (hideTooltip) meta.setHideTooltip(true);
                if (!itemFlags.isEmpty()) meta.addItemFlags(itemFlags.toArray(new ItemFlag[0]));
                item.setItemMeta(meta);
            }
            return item;
        }

        String renderName(Player viewer, Map<String, String> vars) {
            return formatter.render(viewer, name, vars);
        }
    }

    public enum PageListMode {
        FIRST_SLOTS,
        FULLEST_SLOTS,
        MOST_STORED_ITEMS;

        static PageListMode from(String raw) {
            if (raw == null || raw.isBlank()) return FIRST_SLOTS;
            String normalized = raw.trim()
                .replace('-', '_')
                .replace(' ', '_')
                .toUpperCase();
            if (normalized.equals("MOST_USED_ITEMS") || normalized.equals("MOST_USED")) {
                return MOST_STORED_ITEMS;
            }
            try {
                return PageListMode.valueOf(normalized);
            } catch (IllegalArgumentException exception) {
                return FIRST_SLOTS;
            }
        }
    }

    public record PageListConfig(
        PageListMode mode,
        int limit,
        String lineFormat,
        String separator,
        String overflowFormat,
        TextFormatter formatter
    ) {
        static PageListConfig from(ConfigurationSection sec, TextFormatter formatter) {
            if (sec == null) {
                return defaults(formatter);
            }
            return new PageListConfig(
                PageListMode.from(sec.getString("mode", "first-slots")),
                Math.max(0, sec.getInt("limit", 10)),
                sec.getString("line-format", "&7{item_name}"),
                sec.getString("separator", "&8-----"),
                sec.getString("overflow-format", "&8...and {remaining} more"),
                formatter
            );
        }

        private static PageListConfig defaults(TextFormatter formatter) {
            return new PageListConfig(
                PageListMode.FIRST_SLOTS,
                10,
                "&7{item_name}",
                "&8-----",
                "&8...and {remaining} more",
                formatter
            );
        }

        String line(Player viewer, Map<String, String> vars) {
            return formatter.render(viewer, lineFormat, vars);
        }

        String separator(Player viewer) {
            return formatter.render(viewer, separator, Map.of());
        }

        String overflow(Player viewer, int remaining) {
            return formatter.render(viewer, overflowFormat, Map.of(
                "remaining", String.valueOf(remaining)
            ));
        }
    }

    public static final class StorageGui {
        public static final int SLOTS_PER_PAGE = 45;
        static final int INVENTORY_SIZE = 54;

        public final String titleTemplate;
        public final ButtonConfig filler;
        public final ButtonConfig emptySlot;
        public final ButtonConfig slotItem;
        public final ButtonConfig pageIcon;
        public final ButtonConfig currentPageIcon;
        public final PageListConfig pageList;
        private final TextFormatter formatter;

        public StorageGui(
            String titleTemplate,
            ButtonConfig filler,
            ButtonConfig emptySlot,
            ButtonConfig slotItem,
            ButtonConfig pageIcon,
            ButtonConfig currentPageIcon,
            PageListConfig pageList,
            TextFormatter formatter
        ) {
            this.titleTemplate = titleTemplate;
            this.filler = filler;
            this.emptySlot = emptySlot;
            this.slotItem = slotItem;
            this.pageIcon = pageIcon;
            this.currentPageIcon = currentPageIcon;
            this.pageList = pageList;
            this.formatter = formatter;
        }

        public String title(int page, int totalPages) {
            return title(null, page, totalPages);
        }

        public String title(Player viewer, int page, int totalPages) {
            return formatter.render(viewer, titleTemplate, Map.of(
                "page", String.valueOf(page),
                "total_pages", String.valueOf(totalPages)
            ));
        }

        public static StorageGui from(ConfigurationSection sec, TextFormatter formatter) {
            String title = str(sec, "title", "Storage (Page {page}/{total_pages})");
            return new StorageGui(
                title,
                ButtonConfig.from(sec(sec, "filler"),
                    Material.GRAY_STAINED_GLASS_PANE, " ", List.of(), formatter),
                ButtonConfig.from(sec(sec, "empty-slot"),
                    Material.LIGHT_BLUE_STAINED_GLASS_PANE, "&7Available Slot",
                    List.of("&eLeft-click &7to deposit from cursor",
                        "&eShift-click &7from inventory to deposit here"), formatter),
                ButtonConfig.from(sec(sec, "slot-item"),
                    Material.PAPER, "&f{item_name} &7- {quantity} stored",
                    List.of("&7Capacity: &f{capacity}",
                        "&eLeft-click &7to withdraw one stack",
                        "&eShift-click &7to withdraw all"), formatter),
                ButtonConfig.from(sec(sec, "page-icon"),
                    Material.CHEST, "&7Page {page}", List.of(), formatter),
                ButtonConfig.from(sec(sec, "current-page-icon"),
                    Material.ENDER_CHEST, "&fPage {page} &8(current)", List.of(), formatter),
                PageListConfig.from(sec(sec, "page-list"), formatter),
                formatter
            );
        }
    }

    public static final class ArmoryGui {
        static final int INVENTORY_SIZE = 54;
        public static final List<Integer> DEFAULT_SET_SLOTS =
            List.of(21, 22, 23, 30, 31, 32, 39, 40, 41);

        public final String title;
        public final int infoSlot;
        public final int closeSlot;
        public final List<Integer> setSlots;
        public final ButtonConfig filler;
        public final ButtonConfig noSlotFiller;
        public final ButtonConfig closeBtn;
        public final ButtonConfig infoItem;
        public final ButtonConfig occupiedSet;
        public final ButtonConfig emptySet;
        private final TextFormatter formatter;

        public ArmoryGui(
            String title,
            int infoSlot,
            int closeSlot,
            List<Integer> setSlots,
            ButtonConfig filler,
            ButtonConfig noSlotFiller,
            ButtonConfig closeBtn,
            ButtonConfig infoItem,
            ButtonConfig occupiedSet,
            ButtonConfig emptySet,
            TextFormatter formatter
        ) {
            this.title = title;
            this.infoSlot = infoSlot;
            this.closeSlot = closeSlot;
            this.setSlots = setSlots;
            this.filler = filler;
            this.noSlotFiller = noSlotFiller;
            this.closeBtn = closeBtn;
            this.infoItem = infoItem;
            this.occupiedSet = occupiedSet;
            this.emptySet = emptySet;
            this.formatter = formatter;
        }

        public String title(Player viewer) {
            return formatter.render(viewer, title, Map.of());
        }

        public Component component(Player viewer, String template, Map<String, String> vars) {
            return formatter.component(viewer, template, vars);
        }

        public static ArmoryGui from(ConfigurationSection sec, TextFormatter formatter) {
            List<Integer> slots = DEFAULT_SET_SLOTS;
            if (sec != null && sec.contains("set-slots")) {
                List<Integer> cfg = sec.getIntegerList("set-slots");
                if (!cfg.isEmpty()) slots = cfg;
            }
            return new ArmoryGui(
                str(sec, "title", "&5Armory"),
                sec != null ? sec.getInt("info-slot", 4) : 4,
                sec != null ? sec.getInt("close-slot", 49) : 49,
                slots,
                ButtonConfig.from(sec(sec, "filler"),
                    Material.GRAY_STAINED_GLASS_PANE, " ", List.of(), formatter),
                ButtonConfig.from(sec(sec, "no-slot-filler"),
                    Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), formatter),
                ButtonConfig.from(sec(sec, "close-button"),
                    Material.BARRIER, "&cClose", List.of(), formatter),
                ButtonConfig.from(sec(sec, "info-item"),
                    Material.ARMOR_STAND, "&5&lArmory", List.of("&7Slots: &f{slot_count}"), formatter),
                ButtonConfig.from(sec(sec, "occupied-set"),
                    Material.IRON_CHESTPLATE, "&b{set_name}",
                    List.of("&eShift-click &7to equip (swap current gear to inventory)",
                        "&fLeft-click &7to overwrite &8(click twice to confirm)"), formatter),
                ButtonConfig.from(sec(sec, "empty-set"),
                    Material.GRAY_WOOL, "&7Empty Slot {set_index}",
                    List.of("&eLeft-click &7to save current gear (removes from you)"), formatter),
                formatter
            );
        }
    }

    public static final class BankDialogSettings {
        public final String title;
        public final String walletLine;
        public final String balanceLine;
        public final String interestLine;
        public final String depositLabel;
        public final String withdrawLabel;
        public final String upgradesLabel;
        public final String serverBankLabel;
        public final String closeLabel;
        public final String backLabel;
        public final String confirmLabel;
        public final String customAmountLabel;
        public final String depositTitle;
        public final String withdrawTitle;
        public final String remainingCapLine;
        public final String serverBankLine;
        public final String bonusInterestLine;
        public final String presetAllLabel;
        public final String upgradesTitle;
        public final String upgradesLegend;
        public final String upgradesEmpty;
        public final String upgradesOwnedLabel;
        public final String upgradesAvailableLabel;
        public final String upgradesLockedLabel;
        public final String upgradesOwnedTooltip;
        public final String upgradesMissingRequirementLine;
        public final String upgradesCostLine;
        public final String upgradesConfirmTitle;
        public final List<String> upgradesConfirmBody;
        public final String upgradesConfirmButton;
        public final String upgradesCancelButton;
        private final TextFormatter formatter;

        public BankDialogSettings(
            ConfigurationSection sec,
            TextFormatter formatter
        ) {
            this.title = str(sec, "title", "Bank");
            this.walletLine = str(sec, "wallet-line", "Wallet: {wallet}");
            this.balanceLine = str(sec, "balance-line", "Bank: {balance} / {cap}");
            this.interestLine = str(sec, "interest-line", "Interest: {rate}% daily  |  Streak: {streak} days");
            this.depositLabel = str(sec, "deposit-label", "Deposit");
            this.withdrawLabel = str(sec, "withdraw-label", "Withdraw");
            this.upgradesLabel = str(sec, "upgrades-label", "Upgrades");
            this.serverBankLabel = str(sec, "server-bank-label", "Server Bank");
            this.closeLabel = str(sec, "close-label", "Close");
            this.backLabel = str(sec, "back-label", "<- Back");
            this.confirmLabel = str(sec, "confirm-label", "Confirm");
            this.customAmountLabel = str(sec, "custom-amount-label", "Custom Amount");
            this.depositTitle = str(sec, "deposit-title", "Deposit");
            this.withdrawTitle = str(sec, "withdraw-title", "Withdraw");
            this.remainingCapLine = str(sec, "remaining-cap-line", "Remaining cap: {remaining}");
            this.serverBankLine = str(sec, "server-bank-line", "Server Bank: {server_bank}");
            this.bonusInterestLine = str(sec, "bonus-interest-line", "Server bonus: {bonus_rate}");
            this.presetAllLabel = str(sec, "preset-all-label", "All");
            this.upgradesTitle = str(sec, "upgrades-title", "Upgrades");
            this.upgradesLegend = str(sec, "upgrades-legend", "owned = owned   available = available   locked = requirements not met");
            this.upgradesEmpty = str(sec, "upgrades-empty", "No upgrades configured.");
            this.upgradesOwnedLabel = str(sec, "upgrades-owned-label", "&7[owned] {name}");
            this.upgradesAvailableLabel = str(sec, "upgrades-available-label", "&a[available] {name}");
            this.upgradesLockedLabel = str(sec, "upgrades-locked-label", "&c[locked] {name}");
            this.upgradesOwnedTooltip = str(sec, "upgrades-owned-tooltip", "&7Already owned");
            this.upgradesMissingRequirementLine = str(sec, "upgrades-missing-requirement-line", "&c- {requirement}");
            this.upgradesCostLine = str(sec, "upgrades-cost-line", "{requirement}");
            this.upgradesConfirmTitle = str(sec, "upgrades-confirm-title", "Confirm Purchase");
            List<String> confirmBody = sec != null ? sec.getStringList("upgrades-confirm-body") : List.of();
            this.upgradesConfirmBody = confirmBody.isEmpty()
                ? List.of("&7Upgrade: &f{upgrade}", "&7{description}", "&7Requirements:", "{requirements}")
                : confirmBody;
            this.upgradesConfirmButton = str(sec, "upgrades-confirm-button", "&aConfirm Purchase");
            this.upgradesCancelButton = str(sec, "upgrades-cancel-button", "&cCancel");
            this.formatter = formatter;
        }

        public static BankDialogSettings from(ConfigurationSection sec, TextFormatter formatter) {
            return new BankDialogSettings(sec, formatter);
        }

        public Component component(Player viewer, String template, Map<String, String> vars) {
            return formatter.component(viewer, template, vars);
        }

        public String formatWallet(Player viewer, String wallet) {
            return formatter.render(viewer, walletLine, Map.of("wallet", wallet));
        }

        public String formatBalance(Player viewer, String balance, String cap) {
            return formatter.render(viewer, balanceLine, Map.of("balance", balance, "cap", cap));
        }

        public String formatInterest(Player viewer, String rate, String streak) {
            return formatter.render(viewer, interestLine, Map.of("rate", rate, "streak", streak));
        }
    }

    public static final class ServerBankDialogSettings {
        public final String title;
        public final String walletBalanceLine;
        public final String bankBalanceLine;
        public final String serverBalanceLine;
        public final String nextMilestoneLine;
        public final String maxMilestoneLine;
        public final String bonusInterestLine;
        public final String deposit10Label;
        public final String deposit25Label;
        public final String deposit50Label;
        public final String depositAllLabel;
        public final String topUpLabel;
        public final String historyLabel;
        public final String sourceToggleLabel;
        public final String sourceWalletLabel;
        public final String sourceBankLabel;
        public final String contributionsTitle;
        public final String contributionsHeading;
        public final String contributionsEmpty;
        public final String contributionsUnavailable;
        public final String contributionRowFormat;
        public final String adminDepositsTitle;
        public final String adminDepositRowFormat;
        public final String adminTransactionsTitle;
        public final String adminTransactionRowFormat;
        public final String refundButtonLabel;
        public final String refundConfirmTitle;
        public final List<String> refundConfirmBody;
        public final String refundConfirmButton;
        public final String refundCancelButton;
        public final String historyEmpty;
        public final String customAmountLabel;
        public final String confirmLabel;
        public final String backLabel;
        private final TextFormatter formatter;

        private ServerBankDialogSettings(ConfigurationSection sec, TextFormatter formatter) {
            this.title = str(sec, "title", "Server Bank");
            this.walletBalanceLine = str(sec, "wallet-balance-line", "Wallet: {wallet}");
            this.bankBalanceLine = str(sec, "bank-balance-line", "Your Bank: {bank_balance}");
            this.serverBalanceLine = str(sec, "server-balance-line", "Server Bank: {server_bank}");
            this.nextMilestoneLine = str(sec, "next-milestone-line", "Next: {next_milestone} ({remaining} remaining)");
            this.maxMilestoneLine = str(sec, "max-milestone-line", "All milestones reached.");
            this.bonusInterestLine = str(sec, "bonus-interest-line", "Active bonus interest: {bonus_rate}");
            this.deposit10Label = str(sec, "deposit-10-label", "10%");
            this.deposit25Label = str(sec, "deposit-25-label", "25%");
            this.deposit50Label = str(sec, "deposit-50-label", "50%");
            this.depositAllLabel = str(sec, "deposit-all-label", "All");
            this.topUpLabel = str(sec, "top-up-label", "Top Up Goal");
            this.historyLabel = str(sec, "history-label", "History");
            this.sourceToggleLabel = str(sec, "source-toggle-label", "Use Player Bank Balance");
            this.sourceWalletLabel = str(sec, "source-wallet-label", "Wallet");
            this.sourceBankLabel = str(sec, "source-bank-label", "Bank");
            this.contributionsTitle = str(sec, "contributions-title", "Server Bank History");
            this.contributionsHeading = str(sec, "contributions-heading", "&6Recent Contributions");
            this.contributionsEmpty = str(sec, "contributions-empty", "&7No public contributions yet.");
            this.contributionsUnavailable = str(sec, "contributions-unavailable", "&cContribution history is unavailable.");
            this.contributionRowFormat = str(sec, "contribution-row-format",
                "&7#{transaction_id} &f{player}&7 donated &f{amount}&7 via &f{source}&7 at &f{created_at}");
            this.adminDepositsTitle = str(sec, "admin-deposits-title", "Server Bank Deposits");
            this.adminDepositRowFormat = str(sec, "admin-deposit-row-format",
                "&7#{transaction_id} &f{player}&7 donated &f{amount}&7 via &f{source}&7 at &f{created_at}");
            this.adminTransactionsTitle = str(sec, "admin-transactions-title", "Server Bank Transactions");
            this.adminTransactionRowFormat = str(sec, "admin-transaction-row-format",
                "&7#{transaction_id} &f{type}&7 {amount} -> &f{balance}&7 ({actor}{reason})");
            this.refundButtonLabel = str(sec, "refund-button-label", "&cRefund");
            this.refundConfirmTitle = str(sec, "refund-confirm-title", "Confirm Refund");
            List<String> refundBody = sec != null ? sec.getStringList("refund-confirm-body") : List.of();
            this.refundConfirmBody = refundBody.isEmpty()
                ? List.of(
                    "&7Transaction: &f{transaction_id}",
                    "&7Player: &f{player}",
                    "&7Amount: &f{amount}",
                    "&7Reason: &f{reason}"
                )
                : refundBody;
            this.refundConfirmButton = str(sec, "refund-confirm-button", "&aConfirm Refund");
            this.refundCancelButton = str(sec, "refund-cancel-button", "&cCancel");
            this.historyEmpty = str(sec, "history-empty", "&7No history entries found.");
            this.customAmountLabel = str(sec, "custom-amount-label", "Custom Amount");
            this.confirmLabel = str(sec, "confirm-label", "Confirm");
            this.backLabel = str(sec, "back-label", "<- Bank");
            this.formatter = formatter;
        }

        public static ServerBankDialogSettings from(ConfigurationSection sec, TextFormatter formatter) {
            return new ServerBankDialogSettings(sec, formatter);
        }

        public Component component(Player viewer, String template, Map<String, String> vars) {
            return formatter.component(viewer, template, vars);
        }
    }

    public static final class VaultDialogSettings {
        public final String title;
        public final String bankLabel;
        public final String storageLabel;
        public final String armoryLabel;
        public final String closeLabel;
        private final TextFormatter formatter;

        private VaultDialogSettings(ConfigurationSection sec, TextFormatter formatter) {
            this.title = str(sec, "title", "HavenVault");
            this.bankLabel = str(sec, "bank-label", "Bank");
            this.storageLabel = str(sec, "storage-label", "Storage");
            this.armoryLabel = str(sec, "armory-label", "Armory");
            this.closeLabel = str(sec, "close-label", "Close");
            this.formatter = formatter;
        }

        public static VaultDialogSettings from(ConfigurationSection sec, TextFormatter formatter) {
            return new VaultDialogSettings(sec, formatter);
        }

        public Component component(Player viewer, String template) {
            return formatter.component(viewer, template, Map.of());
        }
    }

    private static String str(ConfigurationSection sec, String key, String def) {
        return sec != null ? sec.getString(key, def) : def;
    }

    private static ConfigurationSection sec(ConfigurationSection parent, String key) {
        return parent != null ? parent.getConfigurationSection(key) : null;
    }
}
