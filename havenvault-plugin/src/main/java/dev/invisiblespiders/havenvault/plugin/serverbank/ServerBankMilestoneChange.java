package dev.invisiblespiders.havenvault.plugin.serverbank;

import java.util.Objects;
import java.util.Optional;

public record ServerBankMilestoneChange(
    ServerBankMilestoneSnapshot previous,
    ServerBankMilestoneSnapshot current
) {
    public ServerBankMilestoneChange {
        Objects.requireNonNull(previous, "previous");
        Objects.requireNonNull(current, "current");
    }

    public boolean reached() {
        return compareCurrentMilestones(current.current(), previous.current()) > 0;
    }

    public boolean lost() {
        return compareCurrentMilestones(current.current(), previous.current()) < 0;
    }

    public static Optional<ServerBankMilestoneChange> between(
        ServerBankMilestoneSnapshot previous,
        ServerBankMilestoneSnapshot current
    ) {
        if (sameCurrentMilestone(previous.current(), current.current())) {
            return Optional.empty();
        }
        return Optional.of(new ServerBankMilestoneChange(previous, current));
    }

    private static boolean sameCurrentMilestone(
        Optional<ServerBankMilestone> previous,
        Optional<ServerBankMilestone> current
    ) {
        return previous.map(ServerBankMilestone::id).equals(current.map(ServerBankMilestone::id));
    }

    private static int compareCurrentMilestones(
        Optional<ServerBankMilestone> left,
        Optional<ServerBankMilestone> right
    ) {
        if (left.isEmpty() && right.isEmpty()) return 0;
        if (left.isPresent() && right.isEmpty()) return 1;
        if (left.isEmpty()) return -1;
        return left.orElseThrow().amount().compareTo(right.orElseThrow().amount());
    }
}
