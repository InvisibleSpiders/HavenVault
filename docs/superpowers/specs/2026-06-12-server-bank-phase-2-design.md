# Server Bank Phase 2 Design

## Goal

Phase 2 makes the server bank visible and useful before voting/events exist. It adds configurable milestones, applies milestone interest bonuses to player bank accrual, shows the bonus in `/bank`, and adds a player-facing server-bank dialog with a direct transfer path from the player's HavenVault bank balance into the server-bank ledger.

Voting, event actions, reward queues, rerolls, refunds, and admin history dialogs remain out of scope for this phase.

## Player Experience

Players can open the server-bank dialog from `/serverbank` with no arguments and from the `/bank` dialog through a configurable button.

The server-bank dialog shows:

- the player's HavenVault bank balance
- the current server-bank balance
- the active milestone name and bonus, or a configurable no-milestone line
- the next milestone name and target
- the amount still needed to hit the next milestone

The dialog includes donation controls that mirror the existing bank deposit/withdraw dialogs:

- percentage buttons based on the player's current HavenVault bank balance
- a custom amount input
- an `All` button
- a `Top Up Milestone` button when the player has enough bank balance to cover the remaining amount to the next milestone
- a back button to return to `/bank` when opened from the bank dialog

Bank-to-server-bank transfers may reduce the player's bank balance to zero, but they must never make it negative. These transfers do not touch the wallet or ExcellentEconomy. They move money from the player's HavenVault bank account into HavenVault's internal server-bank ledger.

## Ledger Behavior

Phase 1 already records server-bank donations through `ServerBankRepository.recordDonation(...)`. Phase 2 extends the service layer with a bank-funded donation operation:

```text
donateFromBank(playerId, playerName, amount, bankService)
```

The operation:

- validates the amount is positive and normalized to two decimals
- withdraws the amount from the player's HavenVault bank balance
- records a server-bank player donation transaction with a source such as `bank-transfer`
- compensates the player bank balance if the server-bank ledger write fails after the bank withdrawal
- returns `INSUFFICIENT_FUNDS` if the player's bank balance is too low

The service must not call the external economy for this path.

## Milestones

Milestones are configured under `server-bank.milestones` in `config.yml`.

Example:

```yaml
server-bank:
  milestones:
    community-i:
      display-name: "Community Fund I"
      amount: "100000.00"
      interest-bonus: "0.0010"
    community-ii:
      display-name: "Community Fund II"
      amount: "500000.00"
      interest-bonus: "0.0025"
```

Milestone rules:

- milestone amounts must be positive
- interest bonuses must be zero or positive
- invalid milestone entries are skipped with a startup warning
- the active milestone is the highest configured milestone whose amount is less than or equal to the current server-bank balance
- the next milestone is the lowest configured milestone above the current server-bank balance
- if the server-bank balance decreases below a threshold, the active bonus drops to the previous tier or zero

Milestone calculation should be pure and testable. The milestone registry should not touch Bukkit state.

When a ledger mutation changes the active milestone tier, HavenVault broadcasts a configurable server announcement. Upward announcements should name the milestone and explain what players earned from it, such as the new server-bank interest bonus. Downward announcements should name the milestone that was lost and explain the new active bonus, including zero when no milestone remains active. Announcements only fire when the active milestone tier changes; they do not fire repeatedly while the balance remains within the same tier.

## Interest Bonus

The active server-bank milestone bonus is added on top of the player's normal bank interest rate when login accrual is calculated.

Players with `havenvault.serverbank.exempt.interest` do not receive the bonus. The `/bank` dialog should hide or show a configurable exemption line for these players instead of implying they are receiving the bonus.

The personal `bank.rates.max-rate` cap continues to cap the personal/streak portion. The server-bank milestone bonus is added after that cap, while the existing daily interest cap and bank balance headroom still limit the final money earned. Phase 2 does not add a cap bypass setting.

The `/bank` dialog shows:

- base/personal interest line as it does today
- server-bank bonus line when a non-exempt player has an active bonus
- total effective interest line when the bonus applies
- optional no-bonus/exempt lines controlled through `gui.yml`

## Configurability

New text belongs in the existing files:

- `config.yml`: milestone definitions and any behavior toggles
- `gui.yml`: server-bank dialog titles, body lines, buttons, tooltips, and `/bank` bonus display lines
- `messages.yml`: donation success/failure messages and command fallback messages

All new text supports HavenVault internal placeholders and PlaceholderAPI through the existing formatting path.

Useful placeholders:

- `{bank_balance}`, `{bank_balance_raw}`
- `{server_bank_balance}`, `{server_bank_balance_raw}`
- `{active_milestone}`
- `{active_bonus}`, `{active_bonus_percent}`
- `{next_milestone}`
- `{next_milestone_amount}`, `{next_milestone_amount_raw}`
- `{remaining}`, `{remaining_raw}`
- `{amount}`, `{amount_raw}`
- `{total_rate}`, `{total_rate_percent}`
- `{milestone}`
- `{milestone_bonus}`, `{milestone_bonus_percent}`

## Commands

`/serverbank` with no arguments opens the server-bank dialog for players.

Existing text commands remain:

```text
/serverbank balance
/serverbank deposit <amount>
```

`/serverbank deposit <amount>` continues to donate from the player's wallet. The new dialog transfer path donates from the player's HavenVault bank balance.

## Permissions

Existing `havenvault.serverbank` controls access to the player server-bank command and dialog.

Phase 2 adds:

```text
havenvault.serverbank.exempt.interest
```

This permission is default `false`, so normal players receive milestone bonuses unless a server explicitly grants the exemption.

## Safety

Bank-funded transfers must be transactional from the player's perspective:

- if the player bank withdrawal fails, the server-bank ledger is not changed
- if the server-bank ledger write fails after the withdrawal, the withdrawn amount is restored to the player's bank balance
- if compensation fails, the result message must tell staff that manual reconciliation is needed

Dialog actions must re-read the player's bank balance and server-bank milestone state when clicked. Preset buttons are convenience shortcuts, not stale authority.

## Tests

Phase 2 tests should cover:

- milestone registry parsing, ordering, active tier, next tier, and invalid-entry skipping
- bank login accrual receiving server-bank bonus for non-exempt players
- exempt players not receiving the server-bank bonus
- `/bank` dialog placeholder lines for bonus/no-bonus/exempt states
- `/serverbank` opening a dialog when used without arguments
- server-bank dialog displaying player bank balance, server-bank balance, remaining milestone amount, and top-up availability
- bank-to-server-bank transfer success
- bank-to-server-bank transfer rejecting amounts above the player's bank balance
- compensation when server-bank ledger write fails after bank withdrawal
- milestone announcement broadcasting when a ledger mutation reaches a higher milestone tier
- milestone announcement broadcasting when a ledger mutation drops below the current milestone tier
- config/message/gui defaults and plugin descriptor permission coverage
