package dev.invisiblespiders.havenvault.plugin.serverbank.event;

import java.util.List;

public record ServerBankEventDefinition(
    String id,
    String displayName,
    String summary,
    ServerBankEventCost cost,
    List<ServerBankEventAction> actions
) {}
