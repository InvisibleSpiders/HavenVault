package dev.invisiblespiders.havenvault.plugin.upgrade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import dev.invisiblespiders.haven.api.upgrade.UpgradeEffect;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultBankService;
import dev.invisiblespiders.havenvault.api.service.HavenVaultStorageService;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class HavenVaultUpgradeProviderTest {

    @Test
    void exposesHavenVaultUpgradeProviderSurface() {
        HavenVaultUpgradeProvider provider = new HavenVaultUpgradeProvider(
            HavenVaultUpgradeConfig.from(yaml("""
                categories:
                  bank:
                    name: "Bank"
                    icon: "GOLD_INGOT"
                    sort: 10
                  storage:
                    name: "Storage"
                    icon: "CHEST"
                    sort: 20
                  armory:
                    name: "Armory"
                    icon: "IRON_CHESTPLATE"
                    sort: 30
                upgrades:
                  bank-cap:
                    category: "bank"
                    levels:
                      1:
                        name: "Bank Cap I"
                        requirements:
                          - type: "money"
                            amount: "1000"
                        effects:
                          - type: "bank-cap"
                            amount: "1000"
                  storage-slots:
                    category: "storage"
                    levels:
                      1:
                        name: "Storage Slots I"
                        effects:
                          - type: "storage-slots"
                            count: "1"
                  armory-slots:
                    category: "armory"
                    levels:
                      1:
                        name: "Armory Slots I"
                        effects:
                          - type: "armory-slots"
                            count: "1"
                """)),
            mock(HavenVaultBankService.class),
            mock(HavenVaultStorageService.class),
            mock(HavenVaultArmoryService.class),
            mock(HavenEconomyService.class)
        );

        assertThat(provider.id()).isEqualTo("havenvault");
        assertThat(provider.displayName()).isEqualTo("HavenVault");
        assertThat(provider.categories()).extracting(category -> category.id())
            .containsExactly("bank", "storage", "armory");
        assertThat(provider.definitions()).extracting(definition -> definition.id())
            .containsExactly("havenvault:bank-cap", "havenvault:storage-slots", "havenvault:armory-slots");

        assertEffect(provider, "bank-cap", Map.of("amount", "1000"), BankCapEffect.class);
        assertEffect(provider, "storage-slots", Map.of("count", "1"), StorageSlotsEffect.class);
        assertEffect(provider, "armory-slots", Map.of("count", "1"), ArmorySlotsEffect.class);
        assertThat(provider.requirement("money", Map.of("amount", "1000"))).isPresent();
        assertThat(provider.effect("foreign", Map.of())).isEmpty();
    }

    private static void assertEffect(
        HavenVaultUpgradeProvider provider,
        String type,
        Map<String, String> values,
        Class<? extends UpgradeEffect> expectedType
    ) {
        assertThat(provider.effect(type, values))
            .isPresent()
            .get()
            .isInstanceOf(expectedType);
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
