package dev.invisiblespiders.havenvault.plugin.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import java.math.BigDecimal;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class MoneyFormatterTest {

    @Test
    void usesNumericFallbackInsteadOfEconomyCurrencyName() {
        HavenEconomyService economy = mock(HavenEconomyService.class);
        when(economy.format(0.0)).thenReturn("0.00 vault");

        MoneyFormatter formatter = MoneyFormatter.from(new YamlConfiguration(), economy);

        assertThat(formatter.format(BigDecimal.ZERO)).isEqualTo("0.00");
    }

    @Test
    void canForceConfiguredFallbackPattern() {
        HavenEconomyService economy = mock(HavenEconomyService.class);
        when(economy.format(1000.0)).thenReturn("1,000.00 money");
        YamlConfiguration config = new YamlConfiguration();
        config.set("bank.money-format.use-economy-format", false);
        config.set("bank.money-format.fallback-pattern", "#,##0.00");

        MoneyFormatter formatter = MoneyFormatter.from(config, economy);

        assertThat(formatter.format(new BigDecimal("1000.00"))).isEqualTo("1,000.00");
    }

    @Test
    void exposesFormattedAndRawPlaceholderVariants() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("bank.money-format.fallback-pattern", "#,##0.00");

        MoneyFormatter formatter = MoneyFormatter.from(config, null);
        Map<String, String> vars = formatter.vars("balance", new BigDecimal("42.50"));

        assertThat(vars).containsEntry("balance", "42.50");
        assertThat(vars).containsEntry("balance_raw", "42.50");
    }
}
