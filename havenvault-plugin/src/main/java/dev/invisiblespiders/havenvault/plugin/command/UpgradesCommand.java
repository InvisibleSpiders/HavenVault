package dev.invisiblespiders.havenvault.plugin.command;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.MoneyFormatter;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimChunkUpgradeService;
import dev.invisiblespiders.havenvault.plugin.dialog.UpgradesDialog;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.service.ServerBankService;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class UpgradesCommand implements CommandExecutor, TabCompleter {

    private final HavenVaultBankService bankService;
    private final HavenVaultStorageService storageService;
    private final HavenVaultArmoryService armoryService;
    private final HavenEconomyService economy;
    private final MoneyFormatter moneyFormatter;
    private final Supplier<UpgradeRegistry> upgradeRegistry;
    private final ServerBankService serverBankService;
    private final Supplier<GuiSettings.BankDialogSettings> dialogSettings;
    private final Supplier<GuiSettings.ServerBankDialogSettings> serverBankDialogSettings;
    private final Messages messages;
    private final ClaimChunkUpgradeService claimUpgradeService;

    public UpgradesCommand(
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenEconomyService economy,
        MoneyFormatter moneyFormatter,
        Supplier<UpgradeRegistry> upgradeRegistry,
        Supplier<GuiSettings.BankDialogSettings> dialogSettings,
        Messages messages,
        ClaimChunkUpgradeService claimUpgradeService
    ) {
        this(bankService, storageService, null, economy, moneyFormatter, upgradeRegistry,
            null, dialogSettings, null, messages, claimUpgradeService);
    }

    public UpgradesCommand(
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenVaultArmoryService armoryService,
        HavenEconomyService economy,
        MoneyFormatter moneyFormatter,
        Supplier<UpgradeRegistry> upgradeRegistry,
        Supplier<GuiSettings.BankDialogSettings> dialogSettings,
        Messages messages,
        ClaimChunkUpgradeService claimUpgradeService
    ) {
        this(bankService, storageService, armoryService, economy, moneyFormatter, upgradeRegistry,
            null, dialogSettings, null, messages, claimUpgradeService);
    }

    public UpgradesCommand(
        HavenVaultBankService bankService,
        HavenVaultStorageService storageService,
        HavenVaultArmoryService armoryService,
        HavenEconomyService economy,
        MoneyFormatter moneyFormatter,
        Supplier<UpgradeRegistry> upgradeRegistry,
        ServerBankService serverBankService,
        Supplier<GuiSettings.BankDialogSettings> dialogSettings,
        Supplier<GuiSettings.ServerBankDialogSettings> serverBankDialogSettings,
        Messages messages,
        ClaimChunkUpgradeService claimUpgradeService
    ) {
        this.bankService = Objects.requireNonNull(bankService, "bankService");
        this.storageService = Objects.requireNonNull(storageService, "storageService");
        this.armoryService = armoryService;
        this.economy = economy;
        this.moneyFormatter = Objects.requireNonNull(moneyFormatter, "moneyFormatter");
        this.upgradeRegistry = Objects.requireNonNull(upgradeRegistry, "upgradeRegistry");
        this.serverBankService = serverBankService;
        this.dialogSettings = Objects.requireNonNull(dialogSettings, "dialogSettings");
        this.serverBankDialogSettings = serverBankDialogSettings;
        this.messages = Objects.requireNonNull(messages, "messages");
        this.claimUpgradeService = claimUpgradeService;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player.players-only", "&cPlayers only.");
            return true;
        }
        GuiSettings.ServerBankDialogSettings serverBankSettings =
            serverBankService != null && serverBankDialogSettings != null
                ? serverBankDialogSettings.get()
                : null;
        UpgradesDialog.show(player, bankService, storageService, economy, moneyFormatter,
            upgradeRegistry.get(), serverBankService, armoryService, dialogSettings.get(), serverBankSettings,
            messages, claimUpgradeService);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }
}
