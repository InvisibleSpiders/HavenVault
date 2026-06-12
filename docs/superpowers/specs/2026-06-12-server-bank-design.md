# HavenVault Server Bank Design

## Purpose

The server bank is a HavenVault-owned ledger for community-funded server goals. Players can permanently donate money into the server bank. That balance can unlock milestone interest bonuses and fund voted server events such as giveaways, temporary boosts, configured command rewards, and future integrations with other Haven suite plugins.

The server bank does not use an ExcellentEconomy fake account. HavenVault stores the ledger internally and only uses the economy integration when moving money between a player's wallet and HavenVault-controlled state.

## Scope

This design covers:

- server-bank ledger deposits, admin adjustments, and refunds
- milestone thresholds that affect global interest bonuses
- player-facing server-bank UI
- server-bank contribution and transaction history
- time-limited votes for configurable events
- fixed and range-based event costs
- reroll voting for initial event votes
- event action execution
- queued claimable rewards for voters who disconnect
- exemption permissions
- backup and audit expectations

This design does not implement a full scripting language. Event behavior is configured through explicit action types, placeholder-expanded text, and console commands where appropriate.

## Configurability

All player-facing server-bank text must be configurable through the same file split used by the existing plugin:

- `messages.yml` owns chat messages, command feedback, failure reasons, vote announcements, reward-claim messages, and admin command responses.
- `gui.yml` owns dialog titles, button labels, button tooltips, body lines, list formats, history row formats, vote layouts, server-bank UI lines, reward-claim UI lines, and admin dialog layouts.
- `config.yml` owns behavior, amounts, thresholds, timing, target selection, event definitions, action definitions, reward expiration, and permissions-related feature toggles.

No new player-facing server-bank text should be hard coded when it can reasonably be configured. Defaults should be useful out of the box, but server owners should be able to rename buttons, rewrite descriptions, reorder displayed sections where the Paper dialog API allows it, and change list row formats without editing code.

All new server-bank messages and GUI text support HavenVault internal placeholders such as `{event}`, `{cost}`, `{server_bank_balance}`, `{yes_votes}`, `{no_votes}`, `{reroll_votes}`, `{player}`, `{reward}`, `{expires}`, and `{milestone}` where relevant. PlaceholderAPI placeholders should also work in these text surfaces when PlaceholderAPI is installed.

## Ledger Model

The server bank has one internal ledger balance owned by HavenVault. Player deposits are permanent donations by default.

Deposit rules:

- Deposits move money from a player's wallet into the HavenVault server-bank ledger.
- Deposits are recorded with player UUID, player name snapshot, amount, timestamp, and source command or UI flow.
- Deposits are not withdrawable by players.
- Admins can refund deposits through the transaction-history admin dialog.

Admin ledger rules:

- Admins can increase or decrease the ledger by command.
- Admin adjustments require a reason string when possible.
- Admin adjustments are recorded separately from player deposits and event costs.
- Refunds create a compensating ledger transaction and attempt to pay the player back through the economy.
- Failed refunds do not modify the ledger unless the player payout succeeds.

All ledger movement uses exact decimal values and avoids floating point math.

## Player UI

The player server-bank UI should be reachable from the bank dialog and/or a command such as `/serverbank`.

The UI shows:

- current server-bank balance
- active milestone tier
- active bonus interest rate, if any
- next milestone goal
- progress toward the next milestone
- recent public contribution summary
- active vote, if one exists
- queued rewards awaiting claim

The `/bank` UI also shows the active server-bank bonus when it applies to the viewer. Players with `havenvault.serverbank.exempt.interest` do not see or receive the bonus.

## Milestones

Milestones are configured balance thresholds. Each milestone may define an interest bonus and optional display metadata.

Example:

```yaml
server-bank:
  milestones:
    tier-1:
      amount: "100000.00"
      display-name: "Community Fund I"
      interest-bonus: "0.0010"
    tier-2:
      amount: "500000.00"
      display-name: "Community Fund II"
      interest-bonus: "0.0025"
```

Milestone rules:

- The active milestone is recalculated from the current ledger balance.
- If the ledger drops below a milestone threshold, the bonus drops to the previous eligible tier or zero.
- The server-bank bonus is added on top of the configured personal bank interest calculation.
- The resulting rate still respects configured caps unless a future config explicitly opts out.
- Milestone changes should be visible in the server-bank UI and audit history.

## Voting Model

Server-bank votes are time-limited proposals. Each eligible player has one vote.

Default voting behavior:

- duration defaults to 5 minutes
- minimum vote count is configurable
- pass threshold is configurable
- only eligible players can vote
- vote options are stored, not inferred from transient UI state
- vote results are recorded in history

Vote outcomes:

- If a vote passes, HavenVault re-checks the ledger balance, deducts the locked event cost, and executes the configured event actions.
- If a vote fails, no event cost is deducted.
- If minimum participation is not met, the vote fails with a `minimum-votes-not-met` result.
- If the vote passes but the server bank can no longer afford the locked cost, the vote fails with an `insufficient-server-bank-funds` result and no actions run.

Votes may be created by schedule, random selection, or admin command.

## Event Costs

Every event proposal has a locked cost shown to players before they vote.

Cost types:

```yaml
cost:
  type: fixed
  amount: "25000.00"
```

```yaml
cost:
  type: range
  min: "25000.00"
  max: "50000.00"
```

Range costs are rolled once when the vote is created. The selected amount is stored with the vote and used for display, validation, and ledger deduction. PlaceholderAPI may be used in messages, GUI text, and command strings, but it is not the source of ledger costs unless a future bounded and validated cost type is added.

## Reroll Voting

Initial event vote sessions may include a reroll option:

```text
Yes / No / Reroll
```

Reroll rules:

- Reroll is available only on initial vote sessions.
- Rerolled vote sessions have only `Yes` and `No`.
- Reroll requires a majority of all cast votes.
- If reroll wins, HavenVault deducts the locked reroll cost from the server-bank ledger.
- The original event cost is not deducted when reroll wins.
- The original event actions do not run when reroll wins.
- After a successful reroll, HavenVault immediately creates a new event vote using the configured event-selection rules.
- If the server bank cannot afford the locked reroll cost at resolution time, reroll fails and no new vote is created.

Reroll costs support the same fixed and range structure as event costs:

```yaml
server-bank:
  voting:
    reroll:
      enabled: true
      cost:
        type: fixed
        amount: "5000.00"
```

```yaml
server-bank:
  voting:
    reroll:
      enabled: true
      cost:
        type: range
        min: "2500.00"
        max: "7500.00"
```

The reroll cost is rolled and locked when the initial vote starts so players can make an informed decision.

## Event Actions

Events execute a list of configured actions after a vote passes and the event cost is deducted.

Supported action direction:

- `broadcast`: sends configured messages
- `pay`: pays eligible targets through the economy integration
- `item`: gives configured items through Bukkit inventory APIs
- `interest-boost`: applies a temporary server-bank interest modifier
- `console-command`: runs commands as console for online eligible targets only
- `plugin-hook`: reserved extension point for plugins such as MobRarity

Example:

```yaml
server-bank:
  events:
    diamond-giveaway:
      display-name: "Diamond Giveaway"
      cost:
        type: range
        min: "25000.00"
        max: "50000.00"
      vote:
        duration: "5m"
        minimum-votes: 5
        pass-threshold: "0.50"
      actions:
        - type: broadcast
          messages:
            - "&aThe server bank funded &f{event}&a!"
        - type: item
          target: eligible-voters-and-online
          material: DIAMOND
          amount: 3
          queue-offline-voters: true
        - type: pay
          target: eligible-voters-and-online
          amount: "500.00"
          queue-offline-voters: true
        - type: console-command
          target: eligible-online
          commands:
            - "say {player} received the live event reward"
```

Common placeholders include:

- `{event}`
- `{cost}`
- `{reroll_cost}`
- `{server_bank_balance}`
- `{yes_votes}`
- `{no_votes}`
- `{reroll_votes}`
- `{player}` for per-player actions

PlaceholderAPI placeholders may also be used in messages, GUI text, and command strings when PlaceholderAPI is installed.

## Reward Delivery

Reward delivery uses a hybrid model.

Immediate rewards:

- Online eligible players receive event rewards immediately when the event executes.
- Console commands run only for online eligible targets at execution time.
- Console commands are never queued.

Queued rewards:

- Built-in queue-safe rewards may be queued for eligible voters who logged off before the vote completed.
- Queued rewards expire after a configurable window, defaulting to `7d`.
- Players can claim queued rewards automatically on login when enabled.
- Players can also claim queued rewards through a command when enabled.
- Expired rewards are marked expired in history instead of silently deleted.

Example:

```yaml
server-bank:
  rewards:
    queue-offline-voters: true
    auto-claim-on-login: true
    claim-command-enabled: true
    expire-after: "7d"
```

Console-command actions are excluded from queued rewards to avoid delayed command side effects, permission-state changes, location-sensitive behavior, and duplicate execution risks.

## Target Groups

Action target names should be explicit and conservative.

Recommended targets:

- `eligible-online`: all online players who are eligible for rewards
- `eligible-voters`: eligible players who voted in the passing vote
- `eligible-voters-and-online`: eligible online players plus eligible voters who can receive queue-safe rewards if offline
- `yes-voters`: eligible players who voted yes
- `all-online`: all online players, excluding reward-exempt players where the action gives value

Reward-bearing targets respect `havenvault.serverbank.exempt.rewards`.

## Exemption Permissions

Server-bank exemptions are split by behavior:

```text
havenvault.serverbank.exempt.interest
havenvault.serverbank.exempt.voting
havenvault.serverbank.exempt.rewards
```

Rules:

- Interest-exempt players do not receive server-bank milestone or event interest bonuses.
- Voting-exempt players cannot vote and are not counted toward minimum participation.
- Reward-exempt players do not receive immediate or queued event rewards.

These permissions allow staff, test accounts, or special roles to be excluded without disabling the entire feature.

## Admin Commands

Recommended admin command surface:

```text
/vault admin serverbank balance
/vault admin serverbank add <amount> <reason>
/vault admin serverbank remove <amount> <reason>
/vault admin serverbank deposits
/vault admin serverbank refunds
/vault admin serverbank vote create <event-id> [cost]
/vault admin serverbank vote random [cost]
/vault admin serverbank vote cancel
/vault admin serverbank votes
```

Admin dialogs:

- recent deposits, default limit 10
- recent ledger transactions, default limit 10
- recent votes, default limit 10
- selected vote details
- refund confirmation

Limits should be configurable in `gui.yml` or `config.yml` depending on whether the option affects display only or business behavior.

## Data Model Direction

New persistence areas:

- server-bank ledger state
- server-bank transactions
- server-bank deposit records
- server-bank votes
- server-bank vote ballots
- server-bank event executions
- queued server-bank rewards
- temporary server-bank modifiers

Expected record fields:

- stable IDs for votes, transactions, events, and queued rewards
- player UUIDs where player-specific state is involved
- decimal amount strings or database decimal values
- timestamps for creation, resolution, claim, expiration, and cancellation
- result codes for vote and reward outcomes
- serialized event/action snapshots for auditability

The event and cost snapshots stored with each vote should be sufficient to explain what players voted on even if the config changes later.

## Backups

Server-bank state joins the existing HavenVault backup system as its own backup domain:

```text
plugins/HavenVault/backups/server-bank/
```

Backups should include:

- current ledger balance
- milestone state if stored
- transactions
- deposits and refunds
- votes and ballots
- event executions
- queued rewards
- active temporary modifiers

Backup failures should not disable gameplay, but they should be visible through admin diagnostics or backup status messages.

## Error Handling And Safety

Ledger safety:

- Costs are deducted only after a vote passes and affordability is rechecked.
- Failed events do not deduct event costs.
- Failed rerolls do not deduct reroll costs.
- Ledger mutations are transactional.

Voting safety:

- A player can vote once per vote.
- Minimum participation is checked at resolution.
- Reroll requires a majority of all cast votes.
- Rerolled votes cannot be rerolled again.

Reward safety:

- Console commands are never queued.
- Queue-safe rewards have explicit expiration.
- Claims are idempotent.
- Expired rewards cannot be claimed.
- Reward-exempt players are skipped.

Config safety:

- Invalid event definitions should be skipped with clear startup warnings.
- Unknown action types should not prevent unrelated valid events from loading.
- Invalid money ranges should fail config validation.
- Range minimums must be less than or equal to maximums.

## Testing Strategy

Tests should cover:

- player deposits into the server-bank ledger
- admin ledger adjustments
- refund success and failure behavior
- milestone tier recalculation after balance increases and decreases
- interest bonus application and exemption behavior
- fixed cost vote creation
- range cost vote creation and locked selected cost
- pass, fail, minimum-vote, and insufficient-funds vote outcomes
- one vote per player
- reroll majority-of-all-votes requirement
- reroll cost deduction and new vote creation
- rerolled vote sessions excluding reroll
- event action execution order
- console-command actions running only for online eligible players
- queue-safe reward creation for voters who logged off
- queued reward auto-claim on login
- queued reward command claim
- queued reward expiration
- PlaceholderAPI expansion in messages, GUI text, and command strings
- backup inclusion for server-bank state

## Implementation Phasing

Recommended PR-sized phases:

1. Ledger and deposits: tables, service, player deposit command/UI, admin balance adjustment, backups.
2. Milestones and interest: milestone config, recalculation, `/bank` bonus display, exemption permission.
3. Server-bank UI and history: player UI, admin deposits/history dialogs, refund flow.
4. Voting foundation: vote tables, scheduler/admin creation, ballots, resolution, fixed/range costs.
5. Event action engine: built-in actions, console commands, placeholders, safety validation.
6. Reward queue: offline voter queueing, login claim, claim command, expiration.
7. Reroll votes: initial-session reroll option, reroll cost, rerolled vote creation, tests.
8. Future hooks: plugin-hook extension points for MobRarity and other integrations.
