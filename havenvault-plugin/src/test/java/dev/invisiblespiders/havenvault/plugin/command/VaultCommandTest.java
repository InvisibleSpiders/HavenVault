package dev.invisiblespiders.havenvault.plugin.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.invisiblespiders.havenvault.api.model.VaultFailure;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.plugin.bank.MoneyFormatter;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.claim.ClaimLimitService;
import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankBalanceRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankRefundRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionRecord;
import dev.invisiblespiders.havenvault.plugin.persistence.serverbank.ServerBankTransactionType;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankHistoryEntry;
import dev.invisiblespiders.havenvault.plugin.serverbank.ServerBankRefundResult;
import dev.invisiblespiders.havenvault.plugin.service.ServerBankService;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import dev.invisiblespiders.havenvault.plugin.text.TextFormatter;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class VaultCommandTest {
    private static final UUID PLAYER_ID =
        UUID.fromString("00000000-0000-0000-0000-000000000707");

    @Test
    void adminServerBankRefundUsesServiceAndRendersSuccessMessage() {
        ServerBankService serverBankService = mock(ServerBankService.class);
        CommandSender sender = adminSender();
        YamlConfiguration messagesConfig = new YamlConfiguration();
        messagesConfig.set("admin.server-bank.refund-success",
            "{transaction_id}|{refund_transaction_id}|{player}|{amount}|{balance}");
        VaultCommand command = command(serverBankService, messagesConfig);
        ServerBankRefundResult refund = refundResult();
        when(serverBankService.refundDonation(7L, "Admin", "mistake"))
            .thenReturn(VaultResult.success(refund));

        command.onCommand(sender, mock(Command.class), "hvault",
            new String[] {"admin", "serverbank", "refund", "7", "mistake"});

        verify(serverBankService).refundDonation(7L, "Admin", "mistake");
        verify(sender).sendMessage("7|8|SpiderFriend|25.00|0.00");
    }

    @Test
    void adminServerBankRefundRequiresReason() {
        ServerBankService serverBankService = mock(ServerBankService.class);
        CommandSender sender = adminSender();
        YamlConfiguration messagesConfig = new YamlConfiguration();
        messagesConfig.set("admin.server-bank.refund-usage",
            "Usage: /vault admin serverbank refund <transaction-id> <reason>");
        VaultCommand command = command(serverBankService, messagesConfig);

        command.onCommand(sender, mock(Command.class), "hvault",
            new String[] {"admin", "serverbank", "refund", "7"});

        verify(sender).sendMessage("Usage: /vault admin serverbank refund <transaction-id> <reason>");
    }

    @Test
    void adminServerBankRefundRendersServiceFailure() {
        ServerBankService serverBankService = mock(ServerBankService.class);
        CommandSender sender = adminSender();
        YamlConfiguration messagesConfig = new YamlConfiguration();
        messagesConfig.set("admin.server-bank.refund-failed", "Refund failed: {reason}");
        VaultCommand command = command(serverBankService, messagesConfig);
        when(serverBankService.refundDonation(7L, "Admin", "mistake"))
            .thenReturn(VaultResult.failure(VaultFailure.STORAGE_ERROR, "already refunded"));

        command.onCommand(sender, mock(Command.class), "hvault",
            new String[] {"admin", "serverbank", "refund", "7", "mistake"});

        verify(sender).sendMessage("Refund failed: already refunded");
    }

    @Test
    void adminServerBankDepositsRendersHistoryRows() {
        ServerBankService serverBankService = mock(ServerBankService.class);
        CommandSender sender = adminSender();
        YamlConfiguration messagesConfig = new YamlConfiguration();
        messagesConfig.set("admin.server-bank.deposit-row",
            "{transaction_id}|{player}|{amount}|{source}|{refund_status}");
        VaultCommand command = command(serverBankService, messagesConfig);
        when(serverBankService.recentAdminDeposits(10))
            .thenReturn(VaultResult.success(List.of(new ServerBankHistoryEntry(donationTransaction(), Optional.empty()))));

        command.onCommand(sender, mock(Command.class), "hvault",
            new String[] {"admin", "serverbank", "deposits"});

        verify(serverBankService).recentAdminDeposits(10);
        verify(sender).sendMessage("7|SpiderFriend|25.00|donation|refundable");
    }

    @Test
    void adminServerBankHistoryDialogRoutingRequiresPlayerAndSettings() {
        Player player = mock(Player.class);
        CommandSender console = mock(CommandSender.class);

        assertThat(VaultCommand.shouldOpenServerBankHistoryDialog(player, () ->
            GuiSettings.from(new YamlConfiguration(), TextFormatter.noop()).serverBankDialog
        )).isTrue();
        assertThat(VaultCommand.shouldOpenServerBankHistoryDialog(console, () ->
            GuiSettings.from(new YamlConfiguration(), TextFormatter.noop()).serverBankDialog
        )).isFalse();
        assertThat(VaultCommand.shouldOpenServerBankHistoryDialog(player, null)).isFalse();
    }

    @Test
    void adminServerBankTransactionsRendersHistoryRows() {
        ServerBankService serverBankService = mock(ServerBankService.class);
        CommandSender sender = adminSender();
        YamlConfiguration messagesConfig = new YamlConfiguration();
        messagesConfig.set("admin.server-bank.transaction-row",
            "{transaction_id}|{type}|{amount}|{actor}|{reason}");
        VaultCommand command = command(serverBankService, messagesConfig);
        when(serverBankService.recentAdminTransactions(10))
            .thenReturn(VaultResult.success(List.of(new ServerBankHistoryEntry(adjustmentTransaction(), Optional.empty()))));

        command.onCommand(sender, mock(Command.class), "hvault",
            new String[] {"admin", "serverbank", "transactions"});

        verify(serverBankService).recentAdminTransactions(10);
        verify(sender).sendMessage("9|ADMIN_ADJUSTMENT|-5.00|Console|event");
    }

    @Test
    void adminServerBankHistoryShowsEmptyMessage() {
        ServerBankService serverBankService = mock(ServerBankService.class);
        CommandSender sender = adminSender();
        YamlConfiguration messagesConfig = new YamlConfiguration();
        messagesConfig.set("admin.server-bank.history-empty", "Nothing here");
        VaultCommand command = command(serverBankService, messagesConfig);
        when(serverBankService.recentAdminDeposits(10)).thenReturn(VaultResult.success(List.of()));

        command.onCommand(sender, mock(Command.class), "hvault",
            new String[] {"admin", "serverbank", "deposits"});

        verify(sender).sendMessage("Nothing here");
    }

    @Test
    void adminBankUpgradePointsAdminsToCoreCommand() {
        HavenVaultBankService bankService = mock(HavenVaultBankService.class);
        UpgradeRegistry registry = mock(UpgradeRegistry.class);
        CommandSender sender = mock(CommandSender.class);
        when(sender.hasPermission("havenvault.admin.bank")).thenReturn(true);
        when(sender.getName()).thenReturn("Admin");
        YamlConfiguration messagesConfig = new YamlConfiguration();
        messagesConfig.set("admin.bank.upgrade-moved", "Use /haven upgrades grant {player} {upgrade}");
        VaultCommand command = new VaultCommand(
            null,
            null,
            null,
            bankService,
            null,
            null,
            MoneyFormatter.from(new YamlConfiguration(), null),
            () -> registry,
            () -> null,
            name -> Optional.of(PLAYER_ID),
            new Messages(() -> messagesConfig, TextFormatter.noop())
        );

        command.onCommand(sender, mock(Command.class), "hvault",
            new String[] {"admin", "bank", "upgrade", "SpiderFriend", "havenvault:bank-cap"});

        verify(registry, never()).find("havenvault:bank-cap");
        verify(bankService, never()).recordUpgrade(PLAYER_ID, "havenvault:bank-cap");
        verify(sender).sendMessage("Use /haven upgrades grant SpiderFriend havenvault:bank-cap");
    }

    @Test
    void adminBankTabCompletionNoLongerAdvertisesLegacyUpgradeBranch() {
        CommandSender sender = mock(CommandSender.class);
        when(sender.hasPermission("havenvault.admin.bank")).thenReturn(true);
        VaultCommand command = new VaultCommand(
            null,
            null,
            null,
            null,
            null,
            null,
            MoneyFormatter.from(new YamlConfiguration(), null),
            () -> mock(UpgradeRegistry.class),
            () -> null,
            name -> Optional.of(PLAYER_ID),
            new Messages(YamlConfiguration::new, TextFormatter.noop())
        );

        assertThat(command.onTabComplete(sender, mock(Command.class), "hvault",
            new String[] {"admin", "bank", ""})).containsExactly("cap");
    }

    @Test
    void adminClaimLimitUsesConfigurableMessages() {
        ClaimLimitService claimLimitService = mock(ClaimLimitService.class);
        CommandSender sender = mock(CommandSender.class);
        when(sender.hasPermission("havenvault.admin.claim")).thenReturn(true);
        YamlConfiguration messagesConfig = new YamlConfiguration();
        messagesConfig.set("admin.claim.limit-set", "claim-set {player} {amount}");
        VaultCommand command = new VaultCommand(
            null,
            null,
            null,
            null,
            null,
            null,
            MoneyFormatter.from(new YamlConfiguration(), null),
            () -> null,
            () -> null,
            name -> Optional.of(PLAYER_ID),
            new Messages(() -> messagesConfig, TextFormatter.noop()),
            claimLimitService
        );

        command.onCommand(sender, mock(Command.class), "hvault",
            new String[] {"admin", "claim", "limit", "set", "SpiderFriend", "12"});

        verify(claimLimitService).setLimit(PLAYER_ID, 12);
        verify(sender).sendMessage("claim-set SpiderFriend 12");
    }

    private static VaultCommand command(ServerBankService serverBankService, YamlConfiguration messagesConfig) {
        return new VaultCommand(
            null,
            null,
            null,
            null,
            serverBankService,
            null,
            MoneyFormatter.from(new YamlConfiguration(), null),
            () -> null,
            () -> null,
            name -> Optional.empty(),
            new Messages(() -> messagesConfig, TextFormatter.noop())
        );
    }

    private static CommandSender adminSender() {
        CommandSender sender = mock(CommandSender.class);
        when(sender.hasPermission("havenvault.admin.serverbank")).thenReturn(true);
        when(sender.getName()).thenReturn("Admin");
        return sender;
    }

    private static ServerBankRefundResult refundResult() {
        ServerBankTransactionRecord original = donationTransaction();
        ServerBankRefundRecord refund = new ServerBankRefundRecord(
            7L,
            8L,
            "Admin",
            "mistake",
            Instant.EPOCH
        );
        return new ServerBankRefundResult(
            original,
            refund,
            new ServerBankBalanceRecord(BigDecimal.ZERO, Instant.EPOCH),
            Optional.empty()
        );
    }

    private static ServerBankTransactionRecord donationTransaction() {
        return new ServerBankTransactionRecord(
            7L,
            ServerBankTransactionType.PLAYER_DONATION,
            new BigDecimal("25.00"),
            new BigDecimal("25.00"),
            Optional.of(PLAYER_ID),
            Optional.of("SpiderFriend"),
            Optional.empty(),
            Optional.of("donation"),
            Instant.EPOCH
        );
    }

    private static ServerBankTransactionRecord adjustmentTransaction() {
        return new ServerBankTransactionRecord(
            9L,
            ServerBankTransactionType.ADMIN_ADJUSTMENT,
            new BigDecimal("-5.00"),
            new BigDecimal("20.00"),
            Optional.empty(),
            Optional.empty(),
            Optional.of("Console"),
            Optional.of("event"),
            Instant.EPOCH
        );
    }
}
