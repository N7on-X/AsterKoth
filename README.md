# AsterKoth

A **King of the Hill** plugin for Paper and Folia, with in-game menus, Discord webhooks and leaderboards.

Stay inside the hill for the whole capture time to win. **Leave, and your count starts again.**

AsterKoth is a fork of [VelKoth](https://github.com/Velmax-Studios/VelKoth) by VelMax Studios (MIT).

## Features

- **Menus** (`/koth` and `/koth admin`): edit arenas, rewards and the schedule without touching a file. Players see live and upcoming KOTHs, rewards and the leaderboard.
- **Fair captures**: the count belongs to one player and resets when they leave, die or disconnect. Enemies on the hill pause it.
- **Discord webhooks**: start, winner, ended without a winner, and an "upcoming" reminder. Every message can be edited and can ping a role.
- **Capture effects**: a coloured zone border, glowing and potion effects for the capturing player.
- **Leaderboards**: today, this week and all time, in a menu, on holograms and as placeholders.
- **Rewards**: items (names and enchantments are kept), money and commands, each with its own win chance.
- **Schedule**: weekly or daily starts, for one arena or a random one.
- **Commands** that run on start, capture, win and end.
- **WorldGuard** regions can be used as the hill, polygons included.
- **Languages**: English, Spanish, German, or your own file.
- Boss bar, action bar, titles, sounds, scoreboard and holograms, each of which can be turned off.

## Requirements

- Paper or Folia **1.21.1 or newer**
- Java 21 (Minecraft 26.1 and newer need Java 25)

Optional: Vault with an economy plugin (money rewards), PlaceholderAPI, WorldGuard, TAB, and a team plugin: BetterTeams, Factions (UUID/Saber), GangsPlus, Guilds, KingdomsX, SuperiorSkyblock2, Towny, UltimateClans, Parties, AxParties or LandClaimPlugin. Teammates do not contest each other.

## Quick start

1. `/koth wand`, then left-click one corner of the hill and right-click the opposite one. Clicking the floor is enough.
2. `/koth create castle`
3. `/koth admin` to set the capture time, rewards and schedule.
4. `/koth start castle`

To use a WorldGuard region instead: `/koth create castle worldguard <region>`. Its shape is copied, so if you edit the region later, delete the arena and create it again.

### Discord

In Discord, open the channel settings > Integrations > Webhooks > New Webhook > Copy URL. Paste it into `discord.webhook-url` in `config.yml`, set `discord.enabled: true`, then run `/koth reload` and `/koth webhook test`. Keep the URL secret: anyone who has it can post in your channel.

## Commands

Players need `asterkoth.use` (everyone has it by default). Admin commands need `asterkoth.admin` (operators).

| Command | What it does |
| :--- | :--- |
| `/koth` | Open the menu |
| `/koth help` | List the commands |
| `/koth next [arena]` | When the next KOTH starts |
| `/koth stats` | Your wins |
| `/koth top [daily\|weekly\|total]` | Leaderboard |

| Admin command | What it does |
| :--- | :--- |
| `/koth admin` | Edit everything in a menu |
| `/koth wand` | Get the selection wand |
| `/koth create <name> [worldguard <region>]` | Create an arena |
| `/koth delete <arena>` | Delete an arena |
| `/koth start\|stop\|pause\|resume <arena>` | Control a KOTH |
| `/koth list` | List arenas |
| `/koth set time <arena> <seconds>` | Capture time |
| `/koth set mode <arena> <capture\|score>` | Stay inside, or first to a number of points |
| `/koth set score <arena> <points>` | Points needed in score mode |
| `/koth set grace <arena> <seconds>` | How long a player may step out (0 = not at all) |
| `/koth set duration <arena> <seconds>` | End with no winner after this long (0 = never) |
| `/koth set name <arena> <text>` | Display name |
| `/koth set region <arena>` | Use your wand selection as the new zone |
| `/koth set hologram <arena> [reset\|<x> <y> <z>]` | Move the hologram |
| `/koth reward add <arena> <reward>` | Add a reward |
| `/koth reward list\|clear <arena>` | List or clear rewards |
| `/koth reward remove <arena> <number>` | Remove a reward |
| `/koth schedule add <day\|daily> <arena\|random> <HH:mm>` | Add a start time |
| `/koth schedule list` | List start times |
| `/koth schedule remove <number>` | Remove a start time |
| `/koth leaderboard place\|remove <daily\|weekly\|total>` | Leaderboard hologram |
| `/koth webhook test` | Send a Discord test message |
| `/koth reload` | Reload the files (ends running KOTHs) |

## Rewards

| Type | Example |
| :--- | :--- |
| Item | `ITEM:diamond:3` |
| Money (Vault) | `ECONOMY:500` |
| Command | `give %player% diamond 3` |

Put a chance in front to make it a lucky reward: `25%|ITEM:diamond:3`. To give custom items, add them in the reward menu.

Only the winner is rewarded. Set `capture.reward-target: TEAM` to reward all their online teammates.

## Placeholders

These need PlaceholderAPI. Add `_<arena>` to the end of those marked * for one arena.

| Placeholder | Value |
| :--- | :--- |
| `%asterkoth_arena%` * | Name of the running arena |
| `%asterkoth_status%` * | Its state |
| `%asterkoth_time%`, `%asterkoth_time_formatted%` * | Time or points left |
| `%asterkoth_owner%`, `%asterkoth_team%` * | Who is capturing |
| `%asterkoth_players%` * | Players on the hill |
| `%asterkoth_next_arena%`, `%asterkoth_next_time%`, `%asterkoth_next_time_formatted%` * | Next scheduled KOTH |
| `%asterkoth_top_<daily\|weekly\|total>_<rank>_<name\|wins>%` | Leaderboard |
| `%asterkoth_wins_<daily\|weekly\|total>%` | The player's own wins |

## Files

| File | Contents |
| :--- | :--- |
| `config.yml` | Capture rules, display, effects, commands, database, Discord |
| `arenas.yml` | Arenas (written by the menus) |
| `schedule.yml` | Start times |
| `lang/*.yml` | All texts. Choose one with `language` in `config.yml` |

Coming from VelKoth? AsterKoth uses its own folder and database, and VelKoth's settings are not imported.

## For developers

`AsterKothAPI` gives access to the arenas. Events are in `io.github.n7onx.asterkoth.api.event`: `KothStartEvent`, `KothCaptureStartEvent`, `KothCaptureStopEvent`, `KothWinEvent` and `KothStopEvent`.

Build with `./gradlew build` (Java 21). The jar is written to `build/libs/`.

## License

[MIT](LICENSE.md). Original work by VelMax Studios.
