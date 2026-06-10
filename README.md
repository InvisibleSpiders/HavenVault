# HavenVault
Paper plugin for virtual item storage, player banking, and armory systems integrated with the Haven plugin suite.

## Runtime
HavenVault is a Paper plugin that depends on HavenCore. The plugin descriptor currently declares the command and permission surface for storage, bank, armory, deposit, and backup administration while the runtime implementation remains intentionally minimal.

Configuration defaults live in `havenvault-plugin/src/main/resources/config.yml`. They define safe baseline sections for virtual storage item restrictions, bank accrual timing and decimal values, armory safety checks, backup retention, and timezone/date behavior.

Player and admin message keys live in `havenvault-plugin/src/main/resources/messages.yml` so future command and service work can consume stable wording without changing the descriptor surface.

## Build
The project uses Gradle with Java 25.

```powershell
.\gradlew.bat -PuseMavenLocal=true test build
```

Use `-PuseMavenLocal=true` for local verification when the HavenCore API dependency is available in Maven Local. CI resolves GitHub Packages with `GITHUB_TOKEN` and runs on pull requests and pushes to `main`.

## Commands And Permissions
| Command | Aliases | Permission | Description |
| --- | --- | --- | --- |
| `/vault` | `/havenvault` | `havenvault.use` | Opens the primary HavenVault command surface. |
| `/storage` | `/store` | `havenvault.storage` | Opens virtual item storage. |
| `/bank` | `/vbank` | `havenvault.bank` | Opens the player bank. |
| `/armory` | `/gear`, `/sets` | `havenvault.armory` | Opens saved gear and set management. |
| `/deposit` | None | `havenvault.bank` | Deposits eligible items or currency into HavenVault systems. |

## Permissions
| Permission | Default | Description |
| --- | --- | --- |
| `havenvault.use` | Everyone | Allows use of the primary HavenVault command surface. |
| `havenvault.storage` | Everyone | Allows use of virtual item storage. |
| `havenvault.bank` | Everyone | Allows use of the player bank. |
| `havenvault.armory` | Everyone | Allows use of armory gear sets. |
| `havenvault.admin.storage` | Operators | Allows administration of virtual item storage. |
| `havenvault.admin.bank` | Operators | Allows administration of player bank systems. |
| `havenvault.admin.armory` | Operators | Allows administration of armory gear sets. |
| `havenvault.admin.backup` | Operators | Allows administration of HavenVault backups. |
| `havenvault.admin` | Operators | Parent permission for storage, bank, armory, and backup administration nodes. |
