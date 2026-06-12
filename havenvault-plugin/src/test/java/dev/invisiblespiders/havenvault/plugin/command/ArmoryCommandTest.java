package dev.invisiblespiders.havenvault.plugin.command;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.invisiblespiders.havenvault.api.model.ArmorySetView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.plugin.armory.ArmoryItemValidator;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import dev.invisiblespiders.havenvault.plugin.text.TextFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ArmoryCommandTest {
    private static final UUID PLAYER_ID =
        UUID.fromString("00000000-0000-0000-0000-000000000321");

    private HavenVaultArmoryService armoryService;
    private Player player;
    private PlayerInventory inventory;
    private ArmoryCommand command;

    @BeforeEach
    void setUp() {
        armoryService = mock(HavenVaultArmoryService.class);
        player = mock(Player.class);
        inventory = mock(PlayerInventory.class);
        when(player.getUniqueId()).thenReturn(PLAYER_ID);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.addItem(any(ItemStack[].class))).thenReturn(new HashMap<>());
        command = new ArmoryCommand(
            armoryService,
            () -> new ArmoryItemValidator(false, false),
            () -> null,
            new Messages(YamlConfiguration::new, TextFormatter.noop())
        );
    }

    @Test
    void saveRemovesEquipmentAfterPersistingSet() {
        ArmorySetView emptySlot = new ArmorySetView(PLAYER_ID, 0, "", false);
        when(armoryService.sets(PLAYER_ID)).thenReturn(List.of(emptySlot));
        when(armoryService.saveSet(any(), anyInt(), any(), any()))
            .thenReturn(VaultResult.success(new ArmorySetView(PLAYER_ID, 0, "", true)));
        ItemStack boots = mockItem(Material.DIAMOND_BOOTS);
        ItemStack helmet = mockItem(Material.DIAMOND_HELMET);
        ItemStack sword = mockItem(Material.DIAMOND_SWORD);
        ItemStack shield = mockItem(Material.SHIELD);
        when(inventory.getArmorContents()).thenReturn(new ItemStack[] {
            boots,
            null,
            null,
            helmet
        });
        when(inventory.getItemInMainHand()).thenReturn(sword);
        when(inventory.getItemInOffHand()).thenReturn(shield);

        command.onCommand(player, mock(Command.class), "armory", new String[] {"save"});

        verify(inventory).setArmorContents(argThat(armor -> armor.length == 4
            && armor[0] == null
            && armor[1] == null
            && armor[2] == null
            && armor[3] == null));
        verify(inventory).setItemInMainHand(isNull());
        verify(inventory).setItemInOffHand(isNull());
    }

    @Test
    void equipReturnsCurrentEquipmentToInventoryAndClearsStoredSet() {
        ArmorySetView occupiedSlot = new ArmorySetView(PLAYER_ID, 0, "raid", true);
        when(armoryService.sets(PLAYER_ID)).thenReturn(List.of(occupiedSlot));
        ItemStack storedHelmet = mockItem(Material.NETHERITE_HELMET);
        ItemStack storedSword = mockItem(Material.NETHERITE_SWORD);
        when(armoryService.loadEquipment(PLAYER_ID, 0)).thenReturn(VaultResult.success(new ItemStack[] {
            storedHelmet,
            null,
            null,
            null,
            storedSword,
            null
        }));
        when(armoryService.clearSet(PLAYER_ID, 0))
            .thenReturn(VaultResult.success(new ArmorySetView(PLAYER_ID, 0, "raid", false)));
        ItemStack currentHelmet = mockItem(Material.DIAMOND_HELMET);
        ItemStack currentSword = mockItem(Material.DIAMOND_SWORD);
        ItemStack currentShield = mockItem(Material.SHIELD);
        when(inventory.getArmorContents()).thenReturn(new ItemStack[] {
            null,
            null,
            null,
            currentHelmet
        });
        when(inventory.getItemInMainHand()).thenReturn(currentSword);
        when(inventory.getItemInOffHand()).thenReturn(currentShield);

        command.onCommand(player, mock(Command.class), "armory", new String[] {"equip", "1"});

        verify(inventory).addItem(org.mockito.ArgumentMatchers.<ItemStack>argThat(item -> item == currentHelmet));
        verify(inventory).addItem(org.mockito.ArgumentMatchers.<ItemStack>argThat(item -> item == currentSword));
        verify(inventory).addItem(org.mockito.ArgumentMatchers.<ItemStack>argThat(item -> item == currentShield));
        verify(armoryService).clearSet(PLAYER_ID, 0);
    }

    private static ItemStack mockItem(Material material) {
        ItemStack item = mock(ItemStack.class);
        doReturn(material).when(item).getType();
        doReturn(item).when(item).clone();
        return item;
    }
}
