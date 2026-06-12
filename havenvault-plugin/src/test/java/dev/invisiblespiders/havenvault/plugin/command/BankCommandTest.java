package dev.invisiblespiders.havenvault.plugin.command;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.havenvault.api.model.BankAccountView;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.bank.MoneyFormatter;
import dev.invisiblespiders.havenvault.plugin.bank.upgrade.UpgradeRegistry;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import dev.invisiblespiders.havenvault.plugin.text.TextFormatter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.command.Command;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class BankCommandTest {

    private static final UUID PLAYER_ID =
        UUID.fromString("00000000-0000-0000-0000-000000000654");

    @Test
    void balanceCommandProvidesFormattedAndRawMoneyPlaceholders() {
        HavenVaultBankService bankService = mock(HavenVaultBankService.class);
        HavenVaultStorageService storageService = mock(HavenVaultStorageService.class);
        UpgradeRegistry upgrades = mock(UpgradeRegistry.class);
        HavenEconomyService economy = mock(HavenEconomyService.class);
        when(economy.format(12.5)).thenReturn("$12.50");
        when(economy.format(1000.0)).thenReturn("$1,000.00");
        YamlConfiguration messagesConfig = new YamlConfiguration();
        messagesConfig.set("bank.balance", "{balance}|{balance_raw}|{cap}|{cap_raw}");
        BankCommand command = new BankCommand(
            bankService,
            storageService,
            economy,
            MoneyFormatter.from(new YamlConfiguration(), economy),
            () -> upgrades,
            () -> null,
            new Messages(() -> messagesConfig, TextFormatter.noop())
        );
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(PLAYER_ID);
        when(bankService.account(PLAYER_ID)).thenReturn(new BankAccountView(
            PLAYER_ID,
            new BigDecimal("12.50"),
            new BigDecimal("1000.00"),
            BigDecimal.ZERO,
            0,
            Optional.<LocalDate>empty()
        ));

        command.onCommand(player, mock(Command.class), "bank", new String[] {"balance"});

        verify(player).sendMessage("$12.50|12.50|$1,000.00|1000.00");
    }
}
