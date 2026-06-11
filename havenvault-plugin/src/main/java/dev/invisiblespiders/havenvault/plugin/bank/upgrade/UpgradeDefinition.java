package dev.invisiblespiders.havenvault.plugin.bank.upgrade;

import java.util.List;

public record UpgradeDefinition(
    String id,
    String displayName,
    String description,
    List<UpgradeRequirement> requirements,
    List<UpgradeEffect> effects
) {}
