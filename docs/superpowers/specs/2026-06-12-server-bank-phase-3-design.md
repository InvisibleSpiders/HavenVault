# Server Bank Phase 3 Design

## Goal

Phase 3 adds the audit and refund layer for the HavenVault server bank. It gives players a configurable view of recent public contributions, gives admins command and dialog access to deposit and ledger history, and adds a safe refund flow for player donations.

Voting, event actions, reward queues, rerolls, and temporary event modifiers remain out of scope for this phase.

## Player Experience

The player-facing server-bank dialog should show recent public contributions in addition to the balance, active milestone, bonus interest, and next goal added in Phase 2.

The public contribution list shows player donation transactions only:

- wallet donations from `/serverbank deposit <amount>`
- bank-balance donations from the server-bank dialog

Admin adjustments, refunds, future event costs, and internal reconciliation transactions are not shown in the public contribution list by default. This keeps the player view focused on community participation rather than administrative ledger details.

The list is configurable:

- display limit defaults to `10`
- empty-state line is configurable
- row format is configurable in `gui.yml`
- rows support HavenVault placeholders and PlaceholderAPI

Useful row placeholders:

- `{transaction_id}`
- `{player}`
- `{amount}`
- `{amount_raw}`
- `{source}`
- `{created_at}`

## Admin Experience

Admins get both command and dialog workflows.

Command workflows:

```text
/vault admin serverbank deposits
/vault admin serverbank transactions
/vault admin serverbank refund <transaction-id> <reason>
```

Dialog workflows:

- `/vault admin serverbank deposits` opens a deposit history dialog for player admins.
- `/vault admin serverbank transactions` opens a ledger history dialog for player admins.
- Console senders receive text output instead of dialogs.
- Each deposit row has a refund action when the deposit is refundable.
- Refund actions open a confirmation dialog before money moves.

History dialogs use configurable limits and row formats. The default display limit is `10`.

Admin deposit rows should show:

- transaction ID
- player name snapshot
- player UUID when useful in tooltip/details
- amount
- source
- timestamp
- refund status

Admin ledger rows should show:

- transaction ID
- transaction type/source
- player name when present
- amount, including negative amounts
- actor/reason when present
- timestamp

## Refund Rules

Only player donation transactions are refundable.

Refundable transaction sources:

- `donation`
- `bank-transfer`

Non-refundable transaction sources:

- admin add/remove
- refund transactions
- future vote/event costs
- future reroll costs
- backup/import/reconciliation records

Refunds require:

- `havenvault.admin.serverbank`
- a transaction ID
- a non-blank reason
- a target player UUID on the original transaction
- original transaction has not already been refunded
- current server-bank ledger can afford the refund amount
- economy wallet payout succeeds

Refund flow:

1. Load the original transaction.
2. Validate it is refundable and not already refunded.
3. Validate the server-bank ledger can afford the refund.
4. Attempt to pay the original player through the economy service.
5. Only after payout succeeds, record a compensating negative ledger transaction.
6. Mark or link the original transaction as refunded.
7. Report success with transaction ID, amount, player, and new server-bank balance.

If wallet payout fails, the server-bank ledger is not changed.

If ledger recording fails after wallet payout succeeds, HavenVault should attempt to compensate by withdrawing the paid amount back from the player's wallet. If compensation also fails, the command result must clearly tell staff that manual reconciliation is required.

## Persistence Direction

Phase 1 already stores server-bank transactions. Phase 3 extends that model to support reliable refunds.

The implementation should support these audit facts:

- transaction ID stable enough for admin commands
- original transaction source
- original player UUID and player name snapshot
- original amount
- refund status
- refund transaction ID when refunded
- refund actor
- refund reason
- refund timestamp

Preferred implementation:

- keep ledger balance and ledger transactions as the source of truth
- add a dedicated refund table keyed by the original transaction ID
- avoid rewriting original monetary transaction amounts
- create a new refund transaction for every successful refund

The refund table should store original transaction ID, refund transaction ID, actor name, reason, and timestamp. A unique key on original transaction ID prevents double refunds even if a command is repeated or a dialog confirm action is clicked twice.

## Messages And GUI Configuration

All new text must be configurable.

`messages.yml` owns:

- command usage
- history empty messages
- refund success
- refund failure
- not-refundable reason
- already-refunded reason
- insufficient server-bank funds
- economy payout failure
- manual reconciliation warning

`gui.yml` owns:

- player contribution list heading/body lines
- player contribution row format
- admin deposits dialog title
- admin deposits row format
- admin transactions dialog title
- admin transactions row format
- refund button label
- refund confirmation title/body/buttons
- empty-state text
- back/close labels

`config.yml` owns:

```yaml
server-bank:
  history:
    public-contributions-limit: 10
    admin-deposits-limit: 10
    admin-transactions-limit: 10
  refunds:
    enabled: true
```

These defaults keep command output and dialog output aligned.

## Safety And Permissions

Existing permission:

```text
havenvault.admin.serverbank
```

controls Phase 3 admin history and refunds.

No new permission is added in Phase 3. Refund authority stays under `havenvault.admin.serverbank`.

Refunds must be idempotent:

- retrying a successful refund must report already refunded
- clicking confirm twice must not pay twice
- command repeat with the same transaction ID must not pay twice

History views must not expose private data beyond what an admin already has permission to see.

## Error Handling

Refund failure results should be specific:

- unknown transaction
- not a player donation
- already refunded
- missing player UUID
- missing reason
- insufficient server-bank funds
- economy unavailable
- economy payout failed
- ledger write failed
- compensation failed, manual reconciliation required

Player-facing history failures should degrade gracefully:

- if history cannot be loaded, show the rest of the server-bank dialog and a configurable history unavailable line
- do not block donations just because contribution history failed

Admin history failures should show a clear failure message and avoid opening a partial confirmation flow.

## Tests

Phase 3 implementation should test:

- public contribution history includes player donations
- public contribution history excludes admin adjustments and refunds
- history limits are read from config
- admin deposit history returns newest deposits first
- admin ledger history returns newest transactions first
- command refund rejects unknown transaction IDs
- command refund rejects non-donation transactions
- command refund rejects already refunded donations
- command refund requires a reason
- command refund rejects when server-bank balance is too low
- successful refund pays the original player, records a negative transaction, and marks the original refunded
- payout failure leaves the ledger untouched
- ledger failure after payout attempts compensation
- compensation failure reports manual reconciliation
- dialog confirmation uses the same service path as command refunds
- GUI/message defaults include every new configurable string

## Phase Boundary

Phase 3 ends when admins can safely inspect recent deposits/transactions and refund player donations through either command or dialog, and players can see recent public contributions.

Phase 4 should start voting foundation:

- vote tables
- ballot storage
- timed vote sessions
- one vote per player
- minimum participation
- pass/fail resolution
- fixed and range costs
