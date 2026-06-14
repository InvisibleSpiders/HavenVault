# Armory Slot Upgrades Design

## Goal

Allow players to purchase additional armory slots through the existing HavenVault upgrade system. Players should start with 1 available armory slot by default, then upgrade toward a configurable maximum.

## Current Context

Armory persistence already supports dynamic per-player slot counts through `HavenVaultArmoryService#setSlotCount`, `addSlots`, and `removeSlots`. Admin commands already use these methods. The upgrade system currently supports bank cap and storage slot effects, but upgrade effects only receive bank and storage services.

The existing `armory.max-sets` config is the natural maximum slot ceiling. No new database table or migration is needed.

## Behavior

- New players should have 1 armory slot available by default.
- `armory.max-sets` remains the configurable maximum armory slot count.
- Upgrade definitions may use a new effect type:

```yml
effects:
  - type: armory-slots
    count: 1
```

- When a player purchases an armory slot upgrade, HavenVault adds the configured number of slots to that player.
- If applying the armory effect would exceed `armory.max-sets`, the purchase fails and the upgrade is not recorded.
- If the armory service returns a failure, the purchase fails and the upgrade is not recorded.
- Requirement consumption should only happen once all effects can be applied safely.

## Config Defaults

Default config should include example armory slot upgrades that are fully editable like the other upgrades:

- `armory-slot-2`: grants the second armory slot.
- Additional examples may be included up to the default `armory.max-sets` if that remains readable.

Each upgrade remains configurable through existing upgrade fields: `display-name`, `description`, `requirements`, and `effects`.

## Architecture

Introduce an `UpgradeContext` object that carries all services needed by upgrade effects: bank, storage, and armory. This avoids widening the effect method repeatedly as more upgrade targets are added later.

Update existing effects to accept `UpgradeContext`, then add `ArmorySlotsEffect`. `ArmorySlotsEffect` will inspect current slot count from `armoryService.sets(playerId).size()`, enforce the configured max, and call `armoryService.addSlots(playerId, count)` only when allowed.

To avoid consuming money/items/XP before a later effect fails, upgrade confirmation should validate all requirements, dry-check all effects, consume requirements, apply effects, then record the upgrade.

## Error Handling

Failures should send the existing `upgrades.record-failed` message with the effect failure reason unless a more specific existing upgrade message applies. Unknown or invalid config should continue to be skipped by `UpgradeRegistry` with a warning.

If the armory service is unavailable, armory slot effects fail cleanly with a clear reason.

## Testing

Add focused tests for:

- Parsing the new `armory-slots` effect type from config.
- Applying an armory slot effect calls `addSlots`.
- Applying an armory slot effect fails when the player would exceed `armory.max-sets`.
- Upgrade purchase does not consume requirements or record the upgrade when an effect fails.
- Default config includes armory upgrades and keeps `armory.max-sets` present.
