package dev.invisiblespiders.havenvault.plugin.bank;

import dev.invisiblespiders.haven.api.service.HavenEconomyService;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Map;
import org.bukkit.configuration.file.FileConfiguration;

public final class MoneyFormatter {

    private static final String DEFAULT_PATTERN = "$#,##0.00";

    private final HavenEconomyService economy;
    private final boolean useEconomyFormat;
    private final DecimalFormat fallbackFormat;

    private MoneyFormatter(HavenEconomyService economy, boolean useEconomyFormat, String fallbackPattern) {
        this.economy = economy;
        this.useEconomyFormat = useEconomyFormat;
        this.fallbackFormat = new DecimalFormat(
            fallbackPattern == null || fallbackPattern.isBlank() ? DEFAULT_PATTERN : fallbackPattern,
            DecimalFormatSymbols.getInstance(Locale.US)
        );
    }

    public static MoneyFormatter from(FileConfiguration config, HavenEconomyService economy) {
        return new MoneyFormatter(
            economy,
            config.getBoolean("bank.money-format.use-economy-format", true),
            config.getString("bank.money-format.fallback-pattern", DEFAULT_PATTERN)
        );
    }

    public String format(double amount) {
        return format(BigDecimal.valueOf(amount));
    }

    public String format(BigDecimal amount) {
        BigDecimal safeAmount = amount == null ? BigDecimal.ZERO : amount;
        if (useEconomyFormat && economy != null) {
            try {
                String formatted = economy.format(safeAmount.doubleValue());
                if (formatted != null && !formatted.isBlank()) {
                    return formatted;
                }
            } catch (RuntimeException ignored) {
                // Fall through to the local pattern if the economy formatter is unavailable.
            }
        }
        return fallbackFormat.format(safeAmount);
    }

    public String raw(BigDecimal amount) {
        BigDecimal safeAmount = amount == null ? BigDecimal.ZERO : amount;
        return safeAmount.toPlainString();
    }

    public Map<String, String> vars(String key, BigDecimal amount) {
        return Map.of(
            key, format(amount),
            key + "_raw", raw(amount)
        );
    }

    public void putVars(Map<String, String> vars, String key, BigDecimal amount) {
        vars.put(key, format(amount));
        vars.put(key + "_raw", raw(amount));
    }
}
