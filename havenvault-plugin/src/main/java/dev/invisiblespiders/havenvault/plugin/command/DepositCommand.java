package dev.invisiblespiders.havenvault.plugin.command;

import dev.invisiblespiders.havenvault.api.model.StorageSlotView;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import dev.invisiblespiders.havenvault.plugin.storage.ItemBlacklist;
import dev.invisiblespiders.havenvault.plugin.storage.ItemIdentity;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class DepositCommand implements CommandExecutor {

    private final HavenVaultStorageService storageService;
    private final Supplier<ItemBlacklist> blacklist;
    private final Messages messages;

    public DepositCommand(
        HavenVaultStorageService storageService,
        Supplier<ItemBlacklist> blacklist,
        Messages messages
    ) {
        this.storageService = storageService;
        this.blacklist = blacklist;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player.players-only", "&cThis command can only be used by players.");
            return true;
        }
        if (!player.hasPermission("havenvault.storage")) {
            messages.send(player, "player.no-permission", "&cYou do not have permission to use that HavenVault feature.");
            return true;
        }
        boolean claimEmpty = args.length >= 1 && args[0].equalsIgnoreCase("all");
        depositInventory(player, claimEmpty);
        return true;
    }

    private void depositInventory(Player player, boolean claimEmpty) {
        List<StorageSlotView> slots = storageService.slots(player.getUniqueId());
        int totalDeposited = 0;

        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item == null || item.getType().isAir()) continue;
            if (blacklist.get().isBlacklisted(item.getType())) continue;

            String fingerprint = ItemIdentity.fingerprint(item);

            for (StorageSlotView slot : slots) {
                boolean matches = slot.itemFingerprint().map(fp -> fp.equals(fingerprint)).orElse(false);
                boolean empty = slot.itemFingerprint().isEmpty() && claimEmpty;
                if (!matches && !empty) continue;

                VaultResult<Long> result = storageService.deposit(player.getUniqueId(), slot.slotIndex(), item);
                if (result.succeeded()) {
                    long deposited = result.value().orElse(0L);
                    if (deposited > 0) {
                        ItemStack toRemove = item.clone();
                        toRemove.setAmount((int) Math.min(deposited, item.getAmount()));
                        player.getInventory().removeItem(toRemove);
                        totalDeposited += (int) deposited;
                        slots = storageService.slots(player.getUniqueId());
                    }
                }
                break;
            }
        }

        if (totalDeposited > 0) {
            messages.send(player, "storage.deposit-success", "&aDeposited &f{amount}&a item(s) into storage.",
                Map.of("amount", String.valueOf(totalDeposited)));
        } else if (!claimEmpty && slots.stream().anyMatch(s -> s.itemFingerprint().isEmpty())) {
            messages.send(player, "storage.no-matching-slots",
                "&eNo matching slots. Use &f/deposit all&e to deposit into available slots.");
        } else {
            messages.send(player, "storage.no-eligible-items", "&eNo eligible items to deposit.");
        }
    }
}
