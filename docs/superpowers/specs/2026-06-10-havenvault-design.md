# HavenVault Design

## Purpose

HavenVault is a standalone Paper plugin for the Haven suite. It provides virtual item storage, personal banking, and armory set management in one installable plugin jar while exposing stable API contracts for other Haven plugins.

The project is API-first. The first implementation should establish the repository, public service contracts, persistence foundation, and reviewable data model before building player-facing gameplay in large chunks.

## Repository Shape

HavenVault is its own GitHub repository and is not a HavenCore pull request.

The repository will contain:

- `havenvault-api`: public interfaces, immutable models, and result types for other Haven plugins.
- `havenvault-plugin`: the Paper plugin implementation, commands, menus, migrations, persistence, backups, and HavenCore integration.

The plugin module produces one installable jar named `HavenVault-<version>.jar`.

Runtime dependencies:

- Required: HavenCore.
- Optional future integrations: HavenClaims, HavenTeleport, and future Haven suite plugins.

The plugin registers its API services with Bukkit `ServicesManager`, following the same suite pattern used by HavenCore and HavenClaims.

## Public API Direction

The API module should define service contracts up front even when implementation arrives in later milestones:

- `HavenVaultStorageService`
- `HavenVaultBankService`
- `HavenVaultArmoryService`

Public models should avoid Bukkit implementation details where possible, but item-specific APIs may need Paper/Bukkit `ItemStack` boundaries for practical plugin integrations. Result types should be explicit and non-throwing for expected player-facing failures such as no slots, blacklisted item, insufficient funds, full inventory, or unsafe armory swap.

## Core Data Model

All player-owned state is keyed by player UUID.

### Storage

- Players have an admin-granted storage slot count.
- Each slot has a `slot_index`, optional item identity/blob, stored quantity, and capacity.
- Capacity is either a numeric maximum or unlimited.
- Empty slots have no item identity and can accept any non-blacklisted item.
- First deposit locks a slot to the exact serialized item identity.
- Matching must preserve and compare the full item identity, including material, amount-normalized metadata, display name, lore, enchantments, damage, custom model data, persistent data, and other serialized item metadata.
- When stored quantity reaches `0`, the slot forgets its item identity and becomes reusable.
- Portable containers such as shulker boxes and bundles are blacklisted by default.
- v1 blacklist is material-based; metadata/PDC blacklist rules are reserved for later.

### Bank

- Each player has exactly one personal bank account.
- The bank stores principal balance, last accrual date, last login/accrual timestamps, streak days, current rate modifier, and relevant cap/upgrade state.
- Live wallet deposits and withdrawals go through HavenCore `HavenEconomyService`.
- Bank balances and interest state are owned by HavenVault tables.
- Balance limits are player-specific and upgradeable.
- Server-bank progression is reserved architecturally but not active in v1.

### Armory

- Players have admin-granted named armory slots.
- Each armory slot stores one equipment snapshot:
  - helmet
  - chestplate
  - leggings
  - boots
  - main hand
  - off hand
- Armory deposits reject non-armor/tool/equipment items.
- Saved items preserve damage, enchantments, names, lore, custom model data, and metadata.
- Swaps are transactional: if every displaced item cannot be safely stored or returned, nothing moves.
- v1 never drops displaced items on the ground.

## Commands And Menus

### Player Commands

| Command | Purpose |
| --- | --- |
| `/vault` | Opens the HavenVault hub menu. |
| `/storage` | Opens virtual item storage directly. |
| `/bank` | Opens the bank menu directly. |
| `/armory` | Opens armory directly. |
| `/deposit` | Quick-deposits only items matching existing storage slots. |
| `/deposit all` | Deposits matching items and may claim empty slots for new item types. |
| `/armory swap <name>` | Equips a named armory set. |
| `/armory equip <name>` | Alias-style command for armory swap. |

Recommended aliases:

- `/havenvault` for `/vault`
- `/store` for `/storage`
- `/vbank` for `/bank`
- `/gear` or `/sets` for `/armory`

### Admin Commands

| Command | Purpose |
| --- | --- |
| `/vault admin storage slots set <player> <amount>` | Sets a player's storage slot count. |
| `/vault admin storage slots add <player> <amount>` | Adds storage slots. |
| `/vault admin storage slots remove <player> <amount> [--force]` | Removes storage slots. Refuses occupied affected slots unless forced. |
| `/vault admin storage slotcap set <player> <slot> <amount|unlimited>` | Sets one slot's capacity. |
| `/vault admin armory slots set <player> <amount>` | Sets armory slot count. |
| `/vault admin armory slots add <player> <amount>` | Adds armory slots. |
| `/vault admin armory slots remove <player> <amount> [--force]` | Removes armory slots. Refuses occupied affected slots unless forced. |

Later admin surfaces can add bank inspection/correction, server-bank milestone administration, backup listing, and restore workflows.

### Menu Behavior

- `/vault` opens a hub with Storage, Bank, and Armory buttons.
- Storage menu shows item, quantity, capacity, locked/empty state, and blacklist/eligibility feedback.
- Normal click opens slot actions.
- Shift-click on a stored item withdraws up to one max stack, limited by stored quantity and free inventory space.
- Shift-click from player inventory deposits up to one max stack into a matching or eligible slot.
- Bank menu shows balance, current interest rate, streak, pending/last interest information, cap, and upgrades.
- Armory menu shows named sets and supports save, equip, and rename actions.

## Permissions

Slots are not granted through permissions. Storage slots and armory slots are durable player state managed by admin commands.

Initial permission direction:

| Permission | Default | Purpose |
| --- | --- | --- |
| `havenvault.use` | `true` | Allows `/vault` hub access. |
| `havenvault.storage` | `true` | Allows storage menu and quick deposit commands. |
| `havenvault.bank` | `true` | Allows personal bank access. |
| `havenvault.armory` | `true` | Allows armory access. |
| `havenvault.admin` | `op` | Parent for admin commands. |
| `havenvault.admin.storage` | `op` | Allows storage slot administration. |
| `havenvault.admin.bank` | `op` | Reserved for bank administration. |
| `havenvault.admin.armory` | `op` | Allows armory slot administration. |
| `havenvault.admin.backup` | `op` | Allows manual backup commands. |

## Bank Interest And Upgrades

Interest is based on server calendar dates, not strict 24-hour timers.

- If a player logs in on a new server date and has not already received that date's accrual, daily interest can apply immediately.
- Multiple logins on the same server date do not duplicate interest.
- A missed day is a full server calendar day with no eligible login/accrual.
- Server timezone is configurable and defaults to the server JVM timezone.
- Offline accrual is capped by config, for example `max-offline-accrual-days: 7`.
- Interest cannot push the account above the player's bank cap unless a future config explicitly allows overflow.

Streak rules:

- Daily eligible login increases the player's interest modifier by one configured step.
- Missed days reduce the streak by `missed days * missed-day-penalty-multiplier`.
- Default missed-day penalty multiplier is `2`.
- Streak cannot reduce interest below the base rate.
- Config controls base rate, step gain, max rate, missed-day penalty multiplier, interval/date behavior, timezone, and offline cap.

Upgrades:

- Upgrades are personal to the player.
- Upgrade requirements may include money, items, exp, or future custom requirement types.
- v1 should define a requirement abstraction even if only money, item, and exp requirements are implemented first.
- Upgrade effects can increase bank cap, storage slot caps, or future feature limits.
- Server-bank milestones are reserved for future global progression and possible global base-interest changes.

Login messaging:

- When auto-collected interest is greater than zero, the player receives a configurable login message.
- Suggested placeholders include `<amount>`, `<rate>`, `<streak>`, `<capped_days>`, and `<balance>`.

## HavenCore Integration

HavenVault depends on HavenCore and uses:

- `HavenDataSource` for the shared database connection and migration registration.
- `HavenEconomyService` for live wallet deposits, withdrawals, and money upgrade requirements.
- `HavenNotificationService` where useful for configurable messages.
- Bukkit `ServicesManager` to register HavenVault API services for other plugins.

Future diagnostics should integrate with HavenCore doctor-style checks or an equivalent suite diagnostics command.

## Persistence

HavenVault uses HavenCore's shared datasource and registers migrations under a HavenVault-specific namespace.

Persistence rules:

- Item stacks are serialized as durable blobs with a separate normalized fingerprint/hash for matching.
- Amount is stored separately from item identity so matching is not affected by stack size.
- Bank balances use integer minor units or `BigDecimal`-safe database fields, never floating point.
- Mutations that move player inventory, bank balance, or armory equipment should be transactional where possible.
- Repository APIs should be deterministic and unit/integration testable with SQLite.

Reserved table areas:

- storage slot grants and slot contents
- bank account state
- bank upgrade state
- armory slot grants and equipment snapshots
- backup metadata
- future server-bank state

## Backups

HavenVault maintains daily plugin-owned backups in separate system folders:

```text
plugins/HavenVault/backups/
  storage/
  bank/
  armory/
  upgrades/
  server-bank/   # reserved future folder
```

Each daily run writes one file per system with the same date/run id, for example:

```text
backups/storage/2026-06-10.json.gz
backups/bank/2026-06-10.json.gz
backups/armory/2026-06-10.json.gz
backups/upgrades/2026-06-10.json.gz
```

Backup behavior:

- Backup cadence is once per server date, configurable by time window or first startup after date change.
- Retention is configurable per system or globally, defaulting to a safe count such as 14 days.
- Pruning only runs after a successful backup for that system.
- If one system backup fails, log that system's failure and continue the others.
- Failed backups do not disable gameplay.
- v1 implements create/list/prune.
- Automatic restore is not in v1. Restore remains manual or future carefully confirmed admin flow.

Admin backup commands:

- `/vault admin backup create`
- `/vault admin backup list`

## Error Handling And Safety

Storage:

- Blacklisted items are rejected with configurable messages.
- Mismatched item identity is rejected with no partial transfer.
- Full slots reject deposits cleanly.
- Withdrawals fail if inventory cannot accept the items.
- Admin slot removal refuses occupied affected slots unless `--force`.
- Forced removal logs admin, target player, affected slots, and deleted quantities.

Bank:

- Deposits and withdrawals are transactional: wallet and bank state both update or neither does.
- Interest accrual is idempotent per server date.
- Login collection cannot duplicate if a player reconnects on the same date.
- Economy unavailable disables bank movement with a clear message; existing bank balances remain safe.

Armory:

- Deposits reject non-armor/tool/equipment items.
- Swaps are all-or-nothing.
- v1 never drops items on the ground.
- Rename, save, and equip actions validate ownership and slot existence.

Backups:

- Backup failure logs a warning and should surface in future diagnostics.
- Pruning only follows successful backup creation.
- Restore is excluded from v1 commands.

## Testing Strategy

Tests should cover:

- item identity matching
- material blacklist checks
- slot capacity math
- empty-slot unlock at zero quantity
- quick deposit selection
- admin slot removal safety and `--force`
- storage repositories with SQLite
- bank repository and interest date logic with an injectable clock
- server timezone behavior
- missed-day streak penalty with default multiplier `2`
- bank deposit/withdraw transaction behavior
- upgrade requirement evaluation
- armory valid/invalid item categories
- armory all-or-nothing swap behavior
- command permissions and tab completion
- per-system backup creation and retention pruning

## Milestones

1. Repo foundation: `havenvault-api`, `havenvault-plugin`, Paper/HavenCore wiring, plugin descriptor, config/messages skeleton, CI.
2. API contracts: storage, bank, armory service interfaces and immutable model/result types.
3. Persistence foundation: HavenCore datasource hookup, migrations, repository test harness.
4. Storage v1: admin slot grants, storage menu, exact item identity, capacity rules, blacklist, `/deposit`, `/deposit all`.
5. Backups v1: separate daily backups for storage, bank, armory, upgrades, and retention pruning.
6. Bank v1: personal account, deposits/withdrawals, server-date interest accrual, login message, upgrade requirement framework.
7. Armory v1: admin-granted named set slots, save/equip/swap, equipment validation.
8. Diagnostics/admin polish: `/vault admin status`, backup list improvements, richer docs, future Haven diagnostics integration.

The first implementation plan should cover milestones 1 through 3 only. Storage v1 should follow in later reviewable chunks.
