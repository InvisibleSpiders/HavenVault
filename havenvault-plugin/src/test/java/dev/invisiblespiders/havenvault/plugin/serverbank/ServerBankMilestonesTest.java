package dev.invisiblespiders.havenvault.plugin.serverbank;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ServerBankMilestonesTest {

    @Test
    void parsesMilestonesSortedByAmount() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("server-bank.milestones.generous.display-name", "Generous");
        config.set("server-bank.milestones.generous.amount", "50000.00");
        config.set("server-bank.milestones.generous.bonus-interest-rate", "0.0100");
        config.set("server-bank.milestones.starter.display-name", "Starter");
        config.set("server-bank.milestones.starter.amount", "10000.00");
        config.set("server-bank.milestones.starter.bonus-interest-rate", "0.0025");

        ServerBankMilestones milestones = ServerBankMilestones.from(config, Logger.getAnonymousLogger());

        assertThat(milestones.all()).extracting(ServerBankMilestone::id)
            .containsExactly("starter", "generous");
    }

    @Test
    void computesCurrentAndNextMilestoneForBalance() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("server-bank.milestones.starter.display-name", "Starter");
        config.set("server-bank.milestones.starter.amount", "10000.00");
        config.set("server-bank.milestones.starter.bonus-interest-rate", "0.0025");
        config.set("server-bank.milestones.generous.display-name", "Generous");
        config.set("server-bank.milestones.generous.amount", "50000.00");
        config.set("server-bank.milestones.generous.bonus-interest-rate", "0.0100");

        ServerBankMilestoneSnapshot snapshot =
            ServerBankMilestones.from(config, Logger.getAnonymousLogger())
                .snapshot(new BigDecimal("12000.00"));

        assertThat(snapshot.current().map(ServerBankMilestone::id)).contains("starter");
        assertThat(snapshot.next().map(ServerBankMilestone::id)).contains("generous");
        assertThat(snapshot.bonusInterestRate()).isEqualByComparingTo(new BigDecimal("0.0025"));
        assertThat(snapshot.remainingToNext()).contains(new BigDecimal("38000.00"));
    }

    @Test
    void emptySnapshotHasNoBonusOrNextGoal() {
        ServerBankMilestoneSnapshot snapshot =
            ServerBankMilestones.empty().snapshot(new BigDecimal("25.00"));

        assertThat(snapshot.current()).isEmpty();
        assertThat(snapshot.next()).isEmpty();
        assertThat(snapshot.bonusInterestRate()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(snapshot.remainingToNext()).isEqualTo(Optional.empty());
    }
}
