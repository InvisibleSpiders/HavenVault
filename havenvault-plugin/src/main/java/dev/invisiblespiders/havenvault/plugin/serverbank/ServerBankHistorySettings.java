package dev.invisiblespiders.havenvault.plugin.serverbank;

import org.bukkit.configuration.file.FileConfiguration;

public record ServerBankHistorySettings(
    int publicContributionsLimit,
    int adminDepositsLimit,
    int adminTransactionsLimit,
    boolean refundsEnabled
) {

    public static ServerBankHistorySettings defaults() {
        return new ServerBankHistorySettings(10, 10, 10, true);
    }

    public static ServerBankHistorySettings from(FileConfiguration config) {
        return new ServerBankHistorySettings(
            limit(config, "server-bank.history.public-contributions-limit"),
            limit(config, "server-bank.history.admin-deposits-limit"),
            limit(config, "server-bank.history.admin-transactions-limit"),
            config.getBoolean("server-bank.refunds.enabled", true)
        );
    }

    private static int limit(FileConfiguration config, String path) {
        return Math.max(1, config.getInt(path, 10));
    }
}
