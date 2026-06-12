package dev.invisiblespiders.havenvault.plugin.serverbank;

import dev.invisiblespiders.havenvault.plugin.bank.MoneyFormatter;
import dev.invisiblespiders.havenvault.plugin.text.Messages;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import org.bukkit.Server;

public final class ServerBankAnnouncements {

    private ServerBankAnnouncements() {}

    public static void announce(
        Server server,
        Messages messages,
        MoneyFormatter moneyFormatter,
        Optional<ServerBankMilestoneChange> change
    ) {
        if (change.isEmpty()) return;
        ServerBankMilestoneChange milestoneChange = change.orElseThrow();
        if (milestoneChange.reached()) {
            broadcast(server, messages.component(
                "server-bank.milestone-reached",
                "&6Server Bank reached &f{milestone}&6 at &f{balance}&6. Bonus interest: &f{bonus_rate}",
                vars(milestoneChange, moneyFormatter)
            ));
        } else if (milestoneChange.lost()) {
            broadcast(server, messages.component(
                "server-bank.milestone-lost",
                "&eServer Bank dropped below &f{previous_milestone}&e. Bonus interest is now &f{bonus_rate}",
                vars(milestoneChange, moneyFormatter)
            ));
        }
    }

    private static void broadcast(Server server, Component component) {
        server.broadcast(component);
    }

    private static Map<String, String> vars(
        ServerBankMilestoneChange change,
        MoneyFormatter moneyFormatter
    ) {
        Map<String, String> vars = new HashMap<>();
        putMoney(vars, moneyFormatter, "balance", change.current().balance());
        change.current().current().ifPresentOrElse(
            milestone -> putMilestone(vars, moneyFormatter, "milestone", milestone),
            () -> {
                vars.put("milestone", "None");
                vars.put("milestone_amount", "0");
                vars.put("milestone_amount_raw", "0");
            }
        );
        change.previous().current().ifPresentOrElse(
            milestone -> putMilestone(vars, moneyFormatter, "previous_milestone", milestone),
            () -> {
                vars.put("previous_milestone", "None");
                vars.put("previous_milestone_amount", "0");
                vars.put("previous_milestone_amount_raw", "0");
            }
        );
        vars.put("bonus_rate", formatRate(change.current().bonusInterestRate()));
        vars.put("bonus_rate_raw", change.current().bonusInterestRate().toPlainString());
        vars.put("previous_bonus_rate", formatRate(change.previous().bonusInterestRate()));
        vars.put("previous_bonus_rate_raw", change.previous().bonusInterestRate().toPlainString());
        return vars;
    }

    private static void putMilestone(
        Map<String, String> vars,
        MoneyFormatter moneyFormatter,
        String prefix,
        ServerBankMilestone milestone
    ) {
        vars.put(prefix, milestone.displayName());
        putMoney(vars, moneyFormatter, prefix + "_amount", milestone.amount());
        vars.put(prefix + "_bonus_rate", formatRate(milestone.bonusInterestRate()));
        vars.put(prefix + "_bonus_rate_raw", milestone.bonusInterestRate().toPlainString());
    }

    private static void putMoney(
        Map<String, String> vars,
        MoneyFormatter moneyFormatter,
        String key,
        BigDecimal amount
    ) {
        if (moneyFormatter != null) {
            moneyFormatter.putVars(vars, key, amount);
            return;
        }
        vars.put(key, amount.toPlainString());
        vars.put(key + "_raw", amount.toPlainString());
    }

    private static String formatRate(BigDecimal rate) {
        return rate.multiply(BigDecimal.valueOf(100)).stripTrailingZeros().toPlainString() + "%";
    }
}
