package dev.invisiblespiders.havenvault.plugin.upgrade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import dev.invisiblespiders.haven.api.upgrade.HavenUpgradeService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import java.util.logging.Logger;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class HavenVaultUpgradeRuntimeTest {

    @Test
    void malformedConfigSkipsProviderRegistrationWithoutThrowing() {
        HavenUpgradeService upgradeService = mock(HavenUpgradeService.class);
        HavenVaultUpgradeRuntime runtime = new HavenVaultUpgradeRuntime(
            () -> upgradeService,
            mock(HavenVaultBankService.class),
            mock(HavenVaultStorageService.class),
            mock(HavenVaultArmoryService.class),
            Logger.getLogger("test")
        );

        AtomicBoolean registered = new AtomicBoolean(true);
        assertThatNoException()
            .isThrownBy(() -> registered.set(runtime.reload(yaml("""
                categories:
                  bank:
                    name: "Bank"
                upgrades:
                  "bad id!":
                    category: "bank"
                    levels:
                      1:
                        name: "Bad"
                        effects:
                          - type: "bank-cap"
                            amount: "1000"
                """))));

        assertThat(registered.get()).isFalse();
        verify(upgradeService).unregisterProvider("havenvault");
        verify(upgradeService, never()).registerProvider(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void validConfigReplacesProviderRegistration() {
        HavenUpgradeService upgradeService = mock(HavenUpgradeService.class);
        HavenVaultUpgradeRuntime runtime = new HavenVaultUpgradeRuntime(
            () -> upgradeService,
            mock(HavenVaultBankService.class),
            mock(HavenVaultStorageService.class),
            mock(HavenVaultArmoryService.class),
            Logger.getLogger("test")
        );

        assertThat(runtime.reload(yaml("""
            categories:
              bank:
                name: "Bank"
            upgrades:
              bank-cap:
                category: "bank"
                levels:
                  1:
                    name: "Bank Cap I"
                    effects:
                      - type: "bank-cap"
                        amount: "1000"
            """))).isTrue();

        verify(upgradeService).unregisterProvider("havenvault");
        verify(upgradeService).registerProvider(org.mockito.ArgumentMatchers.isA(HavenVaultUpgradeProvider.class));
    }

    private static YamlConfiguration yaml(String contents) {
        YamlConfiguration configuration = new YamlConfiguration();
        try {
            configuration.loadFromString(contents);
        } catch (Exception exception) {
            throw new IllegalArgumentException(exception);
        }
        return configuration;
    }
}
