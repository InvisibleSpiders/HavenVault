# Server Bank Phase 4 Design

## Goal

Phase 4 turns the HavenVault server bank into a configurable voting and event system. Server-bank funds can pay for time-limited community votes, execute approved event actions, queue safe rewards for voters who disconnect, and optionally reroll an initial event proposal at a separate server-bank cost.

This phase intentionally includes the larger voting, event, reward queue, and reroll scope because the server owner cannot easily test with multiple live players. Automated tests must simulate multi-player participation and cover the economy-sensitive rules.

## Scope

Phase 4 includes:

- persisted vote sessions, ballots, vote history, and active-vote recovery
- one vote per eligible player
- fixed and range event costs locked when a vote starts
- configurable vote duration, minimum votes, and pass threshold
- event cost deduction only after a vote passes and funds are rechecked
- initial-vote reroll option with separate fixed/range reroll cost
- configurable event definitions and example events
- broadcast, pay, item, console-command, and interest-boost actions
- queued pay/item rewards for eligible voters who go offline before resolution
- reward expiration, auto-claim on login, and manual claim command
- player Server Bank dialog active-vote controls
- admin commands for creating, canceling, resolving, and viewing votes

Phase 4 does not add MobRarity or other external plugin hooks yet. It leaves a clear action-extension boundary so future PRs can add plugin hooks without reshaping the voting model.

## Configuration

Behavior lives under `server-bank.voting`, `server-bank.events`, and `server-bank.rewards` in `config.yml`.

Example voting defaults:

```yaml
server-bank:
  voting:
    enabled: true
    duration: "5m"
    minimum-votes: 2
    pass-threshold: "0.50"
    history-limit: 10
    allow-admin-force-resolve: true
    reroll:
      enabled: true
      cost:
        type: fixed
        amount: "5000.00"
  rewards:
    expire-after: "7d"
    auto-claim-on-login: true
    claim-command-enabled: true
```

Example events ship enabled as templates:

```yaml
server-bank:
  events:
    community-payout:
      enabled: true
      display-name: "Community Payout"
      summary: "Pays eligible players from the server bank."
      cost:
        type: fixed
        amount: "10000.00"
      actions:
        - type: broadcast
          messages:
            - "&6[Server Bank] &e{event} passed. Everyone eligible gets &f{reward_amount}&e."
        - type: pay
          target: eligible-voters-and-online
          amount: "250.00"
          queue-offline-voters: true

    item-giveaway:
      enabled: true
      display-name: "Diamond Giveaway"
      summary: "Gives voters diamonds, queued if they disconnect."
      cost:
        type: range
        min: "15000.00"
        max: "30000.00"
      actions:
        - type: item
          target: eligible-voters-and-online
          material: DIAMOND
          amount: 3
          queue-offline-voters: true

    interest-party:
      enabled: true
      display-name: "Interest Party"
      summary: "Temporarily boosts server-bank interest."
      cost:
        type: fixed
        amount: "25000.00"
      actions:
        - type: interest-boost
          amount: "0.0025"
          duration: "1h"

    command-celebration:
      enabled: true
      display-name: "Command Celebration"
      summary: "Runs configured console commands for online eligible players only."
      cost:
        type: range
        min: "5000.00"
        max: "10000.00"
      actions:
        - type: console-command
          target: eligible-online
          commands:
            - "say {player} joined the Server Bank celebration"
```

Range costs are rolled once at vote creation and stored with the vote snapshot. PlaceholderAPI can be used in messages, GUI text, and console commands, but not as a ledger cost source in this phase.

## Voting Model

Only one active vote may exist at a time.

Vote creation:

- admin starts a specific event vote or a random enabled event vote
- event cost is resolved and locked immediately
- reroll cost is resolved and locked immediately only for initial votes
- the event display name, summary, cost, reroll cost, actions, and target rules are snapshotted
- a vote close time is calculated from the configured or admin-provided duration

Ballots:

- each eligible player UUID can cast one ballot per vote
- choices are `YES`, `NO`, and `REROLL` when reroll is allowed
- changing a vote is allowed before close only if `server-bank.voting.allow-vote-change` is true; default false
- players with `havenvault.serverbank.exempt.voting` cannot vote

Resolution:

- if minimum votes is not met, vote fails and no money moves
- if reroll receives a majority of all cast votes on an initial vote, only the reroll path runs
- if yes votes meet the pass threshold, HavenVault rechecks funds, deducts event cost, and executes actions
- if funds are insufficient at resolution, vote fails and no actions run
- failed votes do not deduct event cost
- every result is stored in vote history with counts and reason

Reroll:

- reroll exists only on initial vote sessions
- rerolled replacement votes cannot be rerolled
- reroll requires a strict majority of all cast votes
- reroll cost is deducted only if reroll wins and the server bank can still afford it
- after a successful reroll, a replacement random event vote starts immediately
- if no eligible replacement event exists, reroll fails without deducting cost

## Event Actions

Actions execute after a vote passes and event cost deduction succeeds.

Supported actions:

- `broadcast`: sends configured messages
- `pay`: pays eligible targets through the economy integration
- `item`: gives configured Bukkit items
- `console-command`: runs commands as console for online eligible players only
- `interest-boost`: records a temporary server-bank interest modifier

Action execution is best-effort after cost deduction. Each action records success/failure in execution history. A failed action does not re-run automatically, but queued rewards remain claimable if they were created.

Console commands are never queued. This avoids delayed command side effects, stale permission/location checks, and accidental bypasses.

## Reward Queue

Queue-safe action types are `pay` and `item`.

Reward queue rules:

- online eligible targets receive rewards immediately
- eligible voters who disconnect before resolution can receive queued pay/item rewards
- queued rewards expire after `server-bank.rewards.expire-after`, default `7d`
- expired rewards are marked expired instead of deleted
- claims are idempotent
- players can auto-claim on login when enabled
- players can run `/serverbank claim` when claim command is enabled
- players with `havenvault.serverbank.exempt.rewards` do not receive immediate or queued rewards

Queued records store the vote ID, event ID, player UUID, reward type, serialized reward payload, created time, expiration time, and claimed/expired state.

## Interest Boosts

The `interest-boost` action adds a temporary bonus on top of milestone interest. The bonus uses the existing interest calculation path and respects `havenvault.serverbank.exempt.interest`.

Temporary boosts store:

- event/vote ID
- rate amount
- start time
- expiration time
- display name or source

Expired boosts are ignored by rate calculation. Cleanup can be lazy during login accrual, command reads, or scheduled maintenance.

## Player UI

The Server Bank dialog shows an active vote section when a vote exists:

- event name
- event summary
- locked cost
- reroll cost when available
- time remaining
- yes/no/reroll counts
- current player's vote, if any
- buttons for Yes, No, and Reroll where eligible

The dialog keeps the existing donation controls and the separate History dialog from PR 41. Voting UI text lives in `gui.yml`.

Useful GUI placeholders:

- `{vote_id}`
- `{event}`
- `{summary}`
- `{cost}`
- `{reroll_cost}`
- `{time_remaining}`
- `{yes_votes}`
- `{no_votes}`
- `{reroll_votes}`
- `{player_vote}`

## Admin Commands

Phase 4 adds admin server-bank vote commands:

```text
/vault admin serverbank vote create <event-id> [duration]
/vault admin serverbank vote random [duration]
/vault admin serverbank vote cancel <reason>
/vault admin serverbank vote resolve
/vault admin serverbank vote status
/vault admin serverbank votes
```

Player command addition:

```text
/serverbank claim
```

Console senders receive text output. Player admins may receive dialogs when the Paper dialog API is appropriate, but commands remain complete without dialogs.

## Messages And GUI Text

All new player-facing and admin-facing text is configurable.

`messages.yml` owns:

- vote started, cast, changed, closed, passed, failed, rerolled, canceled
- claim success, claim empty, claim expired, claim failure
- admin usage and error messages
- action failure summaries

`gui.yml` owns:

- active vote section lines
- Yes / No / Reroll button labels
- vote status/history dialog text
- reward claim dialog text if added
- event summary formatting

All text supports HavenVault placeholders and PlaceholderAPI through the existing formatter.

## Persistence

New tables:

- `havenvault_server_bank_votes`
- `havenvault_server_bank_ballots`
- `havenvault_server_bank_vote_results`
- `havenvault_server_bank_event_executions`
- `havenvault_server_bank_reward_queue`
- `havenvault_server_bank_interest_boosts`

Votes store immutable event snapshots so old vote history remains understandable after config changes.

Ledger deductions use existing server-bank transactions with new reasons:

- `event-cost:<vote-id>`
- `reroll-cost:<vote-id>`

## Permissions

New permissions:

```text
havenvault.serverbank.exempt.voting
havenvault.serverbank.exempt.rewards
```

Existing permissions continue:

```text
havenvault.serverbank
havenvault.serverbank.exempt.interest
havenvault.admin.serverbank
```

## Safety

Safety rules:

- only one active vote at a time
- vote cost and reroll cost are locked at creation
- costs are rechecked before deduction
- event cost deducts only when vote passes
- reroll cost deducts only when reroll wins
- console commands are online-only and never queued
- reward claims are idempotent
- expired rewards cannot be claimed
- invalid events are skipped at config load with warnings
- unknown action types skip that event rather than breaking all events
- all money math uses `BigDecimal`

## Testing Strategy

Tests must simulate multiple player UUIDs and cover:

- fixed and range cost parsing
- example event config parsing
- random event selection skipping disabled/invalid events
- one vote per player
- optional vote-change setting
- minimum participation failure
- pass threshold success/failure
- insufficient funds at resolution
- event cost deduction only after pass
- reroll majority requirement
- reroll cost deduction and replacement vote creation
- rerolled vote excluding reroll option
- action plan creation for broadcast/pay/item/console/interest actions
- console commands never queued
- offline voter pay/item rewards queued
- reward expiration
- manual claim and auto-claim
- exemption permissions for voting, rewards, and interest
- GUI/message/config defaults
- backup export includes new server-bank vote/reward state

## Phase Boundary

Phase 4 is complete when a server owner can configure example events, start a vote, allow simulated or real players to vote, resolve the vote, safely deduct server-bank funds, execute supported actions, queue offline-safe rewards, claim rewards, and inspect vote history.
