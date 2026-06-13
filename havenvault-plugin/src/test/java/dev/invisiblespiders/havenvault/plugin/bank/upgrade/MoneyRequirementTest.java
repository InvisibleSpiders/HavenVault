package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyRequirementTest {

    @Test
    void descriptionDoesNotHardCodeCurrencyName() {
        MoneyRequirement requirement = new MoneyRequirement(new BigDecimal("1000.00"));

        assertThat(requirement.describe()).isEqualTo("1000");
    }
}
