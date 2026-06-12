# HavenVault
Paper plugin for virtual item storage, player banking, and armory systems integrated with the Haven plugin suite.

## Runtime
HavenVault is a Paper plugin that depends on HavenCore. The current runtime registers HavenVault API services and persists storage slot grants/capacity through HavenCore's shared datasource. Player-facing menus, quick deposit, item movement, and admin storage commands are still planned follow-up work.

Configuration defaults live in `havenvault-plugin/src/main/resources/config.yml`. They define safe baseline sections for virtual storage item restrictions, bank accrual timing and decimal values, armory safety checks, backup retention, and timezone/date behavior.

Player and admin message keys live in `havenvault-plugin/src/main/resources/messages.yml`, and GUI titles, item names, lore, and dialog labels live in `havenvault-plugin/src/main/resources/gui.yml`. Both files support HavenVault `{placeholders}`, `&` color codes, and PlaceholderAPI `%placeholders%` when PlaceholderAPI is installed.

## Build
The project uses Gradle with Java 25.

```powershell
.\gradlew.bat -PuseMavenLocal=true test build
```

Use `-PuseMavenLocal=true` for local verification when the HavenCore API dependency is available in Maven Local. CI resolves GitHub Packages with `GITHUB_TOKEN` and runs on pull requests and pushes to `main`.

## Storage Status
Storage persistence is active for slot grants and per-slot capacity. Storage rows already reserve item fingerprint, item blob, and quantity columns for the upcoming item deposit/withdraw work, but this version does not move player inventory items yet.

Admin storage commands are planned for the next PR. Until those commands land, storage slot data is available through the internal service/repository layer.

## Commands And Permissions
| Command | Aliases | Permission | Description |
| --- | --- | --- | --- |
| `/vault` | `/havenvault` | `havenvault.use` | Opens the primary HavenVault command surface. |
| `/storage` | `/store` | `havenvault.storage` | Opens virtual item storage. |
| `/bank` | `/vbank` | `havenvault.bank` | Opens the player bank. |
| `/serverbank` | `/sbank` | `havenvault.serverbank` | View the community server-bank balance or donate with `/serverbank deposit <amount>`. |
| `/armory` | `/gear`, `/sets` | `havenvault.armory` | Opens saved gear and set management. |
| `/deposit` | None | `havenvault.storage` | Deposits eligible items into virtual storage. |

## Permissions
| Permission | Default | Description |
| --- | --- | --- |
| `havenvault.use` | Everyone | Allows use of the primary HavenVault command surface. |
| `havenvault.storage` | Everyone | Allows use of virtual item storage. |
| `havenvault.bank` | Everyone | Allows use of the player bank. |
| `havenvault.serverbank` | Everyone | Allows player access to `/serverbank`. |
| `havenvault.armory` | Everyone | Allows use of armory gear sets. |
| `havenvault.admin.storage` | Operators | Allows administration of virtual item storage. |
| `havenvault.admin.bank` | Operators | Allows administration of player bank systems. |
| `havenvault.admin.serverbank` | Operators | Allows server-bank ledger administration. |
| `havenvault.admin.armory` | Operators | Allows administration of armory gear sets. |
| `havenvault.admin.backup` | Operators | Allows administration of HavenVault backups. |
| `havenvault.admin` | Operators | Parent permission for storage, bank, server-bank, armory, and backup administration nodes. |
