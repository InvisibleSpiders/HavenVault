package dev.invisiblespiders.havenvault.plugin.serverbank.event;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.bukkit.Material;

public record ServerBankEventAction(
    Type type,
    String target,
    List<String> messages,
    List<String> commands,
    Optional<BigDecimal> amount,
    Optional<Material> material,
    int itemAmount,
    Optional<Duration> duration,
    boolean queueOfflineVoters
) {
    public enum Type {
        BROADCAST,
        PAY,
        ITEM,
        CONSOLE_COMMAND,
        INTEREST_BOOST
    }
}
