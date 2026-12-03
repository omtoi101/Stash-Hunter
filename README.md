# Stash-Hunter

[![Release](https://img.shields.io/github/v/release/omtoi101/Stash-Hunter)](https://github.com/omtoi101/Stash-Hunter/releases)
[![License](https://img.shields.io/github/license/omtoi101/Stash-Hunter)](LICENSE)

A [Meteor Client](https://meteorclient.com/) addon that finds stashes on anarchy servers for you. It flies an elytra over an area you choose, scans the loaded chunks for storage and player traces, and reports what it finds to Discord and as Meteor waypoints.

**Minecraft 26.3** · Version 26.3.0 (in development, see the [Changelog](CHANGELOG.md)) · For Minecraft 26.2, use version 26.2.2 · Licensed under the [Apache License 2.0](LICENSE)

Full documentation: **[docs/REFERENCE.md](docs/REFERENCE.md)**

## Features

- **Automated flights:** elytra lawnmower pattern over a rectangle, or an outward spiral. Uses Baritone pathing or the built-in controller. Flights can be paused, saved and resumed.
- **Stash detection:** scans the full world height around you, scores containers and player traces, and filters out natural structures.
- **Seed-aware filtering:** with the world seed of a server, containers inside vanilla structures such as villages and bastions are ignored.
- **Chunk tools:** new and old chunk detection, trail following toward player activity, slime chunk markers.
- **Unattended runs:** automatic elytra repair with XP bottles, recovery from rubber-banding and altitude loss, auto firework, player alarms and auto logout.
- **Looting and indexing:** a storage looter for found stashes, and a chest index with a searchable window.
- **Notifications:** Discord webhooks, chat messages, Meteor waypoints, Xaero's Minimap and a HUD element.

## Modules

All modules are in Meteor's **Stash-Hunter** category.

| Module | What it does |
| --- | --- |
| `stash-hunter` | Core module: scanning, flight control and notifications. |
| `auto-elytra-repair` | Puts on a spare elytra, or lands and repairs the current one with XP bottles. |
| `stuck-detector` | Detects elytra rubber-banding and tries to fix it. |
| `altitude-loss-detector` | Redeploys the elytra when you drop suddenly. |
| `auto-firework` | Keeps up elytra speed with rockets. Off by default. |
| `NewerNewChunks` | Marks new and old chunks, and lets flights follow player trails. |
| `old-chunk-notifier` | Tells you when you fly into old terrain. |
| `slime-chunks` | Marks slime chunks. Needs the world seed. |
| `activated-spawner-detector` | Finds spawners that players have been near. |
| `stacked-minecarts` | Marks stacked minecarts, a common way to hide storage. |
| `cave-disturbance-detector` | Marks blocks that were broken in cave air. |
| `chest-index` | Records what containers hold, per server. Searchable. |
| `storage-looter` | Loots a found stash into your ender chest. Off by default. |
| `dropped-item-esp`, `mob-gear-esp`, `tunnel-esp` | Highlight dropped items, geared mobs and player-dug tunnels. Off by default. |
| `player-alarms`, `online-player-activity`, `auto-logout` | Watch for other players and react, including disconnecting. |

Every module has its own settings. See [Modules and settings](docs/REFERENCE.md#modules-and-settings).

## Commands

`.stashhunter` can be shortened to `.sh`.

| Command | What it does |
| --- | --- |
| `.sh start <x1> <z1> <x2> <z2> [stripWidth]` | Scans the rectangle between two corners. Corners can be absolute, or relative with `~`. |
| `.sh spiral <radius>` | Scans a square spiral outward from your position. |
| `.sh pause` / `.sh resume` | Saves the flight as a trip, and continues it later. |
| `.sh status` | Shows the flight status and progress. |
| `.sh diag` | Shows what the scan saw and why candidates were rejected. |
| `.sh seed <seed>` | Sets the world seed of the current server. |
| `.sh loot` | Loots the nearest found stash with `storage-looter`. |
| `.sh stop` | Stops the current flight. |
| `.sh help` | Prints a command reference in chat. |

The full command list is in [Commands](docs/REFERENCE.md#commands).

## Requirements

- Minecraft **26.3** with [Fabric Loader](https://fabricmc.net/)
- [Meteor Client](https://meteorclient.com/) for 26.3
- Java **25**
- *Optional:* [Baritone](https://github.com/MeteorDevelopment/baritone) for 26.3 (the Meteor fork), for obstacle-aware pathfinding
- *Optional:* [Xaero's Minimap](https://modrinth.com/mod/xaeros-minimap) for 26.3, for stash waypoints on the minimap and World Map
- *Optional:* [SeedCracker X](https://github.com/19MisterX98/SeedcrackerX), to pass its cracked world seed to the seed filter

Fabric API is **not** required.

## Installation

1. Download the latest `.jar` from the [Releases](https://github.com/omtoi101/Stash-Hunter/releases) page. The **Dev Build** (`snapshot`) is rebuilt from every push to `main` and may be ahead of the last numbered release.
2. Put the jar into your `mods` folder, next to Meteor Client.
3. *Optional:* add Baritone as well. Without it, Stash-Hunter uses its built-in flight controller.
4. Start Minecraft with Fabric.

## Quick start

1. **Equip an elytra.** A flight refuses to start without one.
2. **Optional:** set up `auto-elytra-repair` for long runs. It needs a Mending elytra and XP bottles.
3. **Optional:** enable `NewerNewChunks` if you want the flight to follow chunk trails.
4. **Optional:** paste your Discord webhook URL into the `discord-webhook-url` setting of `stash-hunter`. Without it, finds still appear in chat and as waypoints.
5. Get airborne and start a scan, for example a 20,000 × 20,000 area centred on you:

   ```
   .sh start ~-10000 ~-10000 ~10000 ~10000 200
   ```

Use `.sh status` to check progress, and `.sh pause` / `.sh resume` to take a break.

## Discord notifications

Create a webhook in your Discord server (*Server Settings → Integrations → Webhooks*) and paste its URL into `discord-webhook-url`. You get messages for stashes, players, deaths, repairs, disconnects and more. See [Discord notifications](docs/REFERENCE.md#discord-notifications) for the full list.

## Documentation

- [How it works](docs/REFERENCE.md#how-it-works): flight pattern, scan, signal score, filters and reporting
- [Commands](docs/REFERENCE.md#commands)
- [Modules and settings](docs/REFERENCE.md#modules-and-settings)
- [Discord notifications](docs/REFERENCE.md#discord-notifications)
- [HUD](docs/REFERENCE.md#hud)
- [Files it creates](docs/REFERENCE.md#files-it-creates)
- [Troubleshooting](docs/REFERENCE.md#troubleshooting)

## Building from source

You need Git and a JDK. The mod is compiled with Java 25. Gradle downloads JDK 25 through its toolchain support if it isn't installed.

```sh
git clone https://github.com/omtoi101/Stash-Hunter.git
cd Stash-Hunter
./gradlew build        # Windows: gradlew.bat build
```

The jar is written to `build/libs/`. `build` also runs the unit tests and a whitespace check (Spotless). `./gradlew spotlessApply` fixes formatting issues.

## Changelog

See [CHANGELOG.md](CHANGELOG.md) for notable changes.

## License

Licensed under the **Apache License 2.0**. See [LICENSE](LICENSE).

## Credits

- **omtoi**: original author and maintainer.
- **papxx**: port to Minecraft 26.2 and the current Meteor Client.
- **SeedCracker X** (19MisterX98, MIT): optional. Stash-Hunter receives the cracked world seed through its public API (`SeedCrackerAPI`); nothing of it is bundled or copied.
- **PathSeeker** (FaxHack / dev.journey, Apache-2.0): original `ActivatedSpawnerDetector` and `StackedMinecartsDetector`, ported and adapted.
