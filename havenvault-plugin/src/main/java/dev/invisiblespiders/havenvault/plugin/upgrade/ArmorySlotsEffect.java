package dev.invisiblespiders.havenvault.plugin.upgrade;

import dev.invisiblespiders.haven.api.upgrade.UpgradeContext;
import dev.invisiblespiders.haven.api.upgrade.UpgradeEffect;
import dev.invisiblespiders.haven.api.upgrade.UpgradeRequirementResult;
import dev.invisiblespiders.havenvault.api.model.VaultResult;
import dev.invisiblespiders.havenvault.api.service.HavenVaultArmoryService;
import java.util.Objects;

public final class ArmorySlotsEffect implements UpgradeEffect {
    public static final String TYPE = "armory-slots";

    private final HavenVaultArmoryService armoryService;
    private final int count;
    private final int maxSlots;

    public ArmorySlotsEffect(HavenVaultArmoryService armoryService, int count, int maxSlots) {
        this.armoryService = Objects.requireNonNull(armoryService, "armoryService");
        if (count < 1) {
            throw new IllegalArgumentException("count must be >= 1");
        }
        if (maxSlots < 1) {
            throw new IllegalArgumentException("maxSlots must be >= 1");
        }
        this.count = count;
        this.maxSlots = maxSlots;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public UpgradeRequirementResult validate(UpgradeContext context) {
        int current = armoryService.sets(context.targetPlayerId()).size();
        if (current + count > maxSlots) {
            return UpgradeRequirementResult.failure(
                "max-armory-slots",
                "Maximum armory slots reached: " + maxSlots
            );
        }
        return UpgradeRequirementResult.success();
    }

    @Override
    public void apply(UpgradeContext context) {
        requireSuccess(armoryService.addSlots(context.targetPlayerId(), count));
    }

    @Override
    public void rollback(UpgradeContext context) {
        requireSuccess(armoryService.removeSlots(context.targetPlayerId(), count, false));
    }

    private static void requireSuccess(VaultResult<?> result) {
        if (!result.succeeded()) {
            throw new IllegalStateException(result.message());
        }
    }
}
