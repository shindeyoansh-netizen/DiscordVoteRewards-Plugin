# DiscordVoteRewards

Premium-style Paper 1.21.8 plugin that connects a JDA Discord bot slash command to in-game rewards.

## Build

```bash
./gradlew clean build
```

On Windows:

```powershell
.\gradlew.bat clean build
```

The shaded plugin jar is created at `build/libs/DiscordVoteRewards-1.0-SNAPSHOT.jar`.

## Setup

1. Create a Discord application at the Discord Developer Portal.
2. Create a bot, copy its token, and invite it with `applications.commands`.
3. Start the server once so `/plugins/DiscordVoteRewards/` is generated.
4. Put the token and guild ID in `/plugins/DiscordVoteRewards/config.yml`.
5. Restart the server or run `/votebot reload`.

On first startup the plugin creates `/plugins/DiscordVoteRewards/` with `config.yml`, `messages.yml`, `rewards.yml`, `database.db`, and `logs/`.

## Commands

- `/votebot additem <amount>`: save the item in your hand as a reward.
- `/votebot reward money <amount>`: add a Vault economy reward.
- `/votebot reward command <command>`: add a console command reward. Use `%player%`.
- `/votebot rewards`: list configured rewards.
- `/votebot removereward <id>`: remove a reward.
- `/votebot reload`: reload configuration and reconnect the Discord bot.

## Discord Command

The bot registers:

```text
/vote ign:<minecraft_name>
```

The Discord user can claim once per configured cooldown period. Cooldowns and vote counts are stored in SQLite at `/plugins/DiscordVoteRewards/database.db`.

## Optional Hooks

- Vault: enables money rewards.
- PlaceholderAPI: enables `%dv_votes%` and `%dv_cooldown%`.
