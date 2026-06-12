package dev.invisiblespiders.havenvault.plugin.dialog;

import dev.invisiblespiders.havenvault.plugin.menu.GuiSettings;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

public final class VaultNavDialog {

    private VaultNavDialog() {}

    public static void show(Player player, GuiSettings.VaultDialogSettings settings) {
        ClickCallback.Options opts = ClickCallback.Options.builder()
            .uses(1)
            .lifetime(Duration.ofMinutes(10))
            .build();

        ActionButton bankBtn = ActionButton.builder(settings.component(player, settings.bankLabel).color(NamedTextColor.GOLD))
            .action(DialogAction.customClick((view, audience) -> {
                if (audience instanceof Player p) p.performCommand("bank");
            }, opts))
            .build();

        ActionButton storageBtn = ActionButton.builder(settings.component(player, settings.storageLabel).color(NamedTextColor.GREEN))
            .action(DialogAction.customClick((view, audience) -> {
                if (audience instanceof Player p) p.performCommand("storage");
            }, opts))
            .build();

        ActionButton armoryBtn = ActionButton.builder(settings.component(player, settings.armoryLabel).color(NamedTextColor.AQUA))
            .action(DialogAction.customClick((view, audience) -> {
                if (audience instanceof Player p) p.performCommand("armory");
            }, opts))
            .build();

        ActionButton closeBtn = ActionButton.builder(settings.component(player, settings.closeLabel))
            .action(DialogAction.customClick((view, audience) -> {
                if (audience instanceof Player p) p.closeDialog();
            }, opts))
            .build();

        Dialog dialog = Dialog.create(factory ->
            factory.empty()
                .base(DialogBase.builder(settings.component(player, settings.title))
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .build())
                .type(DialogType.multiAction(List.of(bankBtn, storageBtn, armoryBtn), closeBtn, 3))
        );

        player.showDialog(dialog);
    }
}
