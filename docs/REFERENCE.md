# Stash-Hunter: full reference

This is the complete reference for Stash-Hunter: how the scan works, every command and setting, and the troubleshooting guide. For an overview and installation, see the [README](../README.md).

A [Meteor Client](https://meteorclient.com/) addon that finds stashes on anarchy servers for you. It flies an elytra over an area you choose, scans the loaded chunks for clusters of containers and other base blocks, and reports what it finds to Discord and as Meteor waypoints.

It can also follow trails of newly generated chunks toward player activity, land to repair its elytra with XP bottles, and recover from rubber-banding and sudden altitude loss, so it can run for hours without you.

Built for **Minecraft 26.3**. Current version: **26.3.0** (in development; see the [Changelog](../CHANGELOG.md)). For Minecraft 26.2, use version 26.2.2. Licensed under the Apache License 2.0.

## Contents

- [Features](#features)
- [Requirements](#requirements)
- [Installation](#installation)
- [Quick start](#quick-start)
- [How it works](#how-it-works)
- [Commands](#commands)
- [Modules and settings](#modules-and-settings)
- [Discord notifications](#discord-notifications)
- [HUD](#hud)
- [Files it creates](#files-it-creates)
- [Troubleshooting](#troubleshooting)
- [Building from source](#building-from-source)

## Features

- **Automated stash search:** elytra flight over a rectangle (`.sh start`) or an outward spiral (`.sh spiral`), with Baritone pathing or the built-in controller. Flights can be paused, saved and resumed.
- **Stash detection:** scans the full world height around you, scores containers and player traces (signs, beds, portals, named or traded mobs, placed bedrock, ...) with a signal score and filters natural structures. `sensitivity` picks `normal` (default), `sensitive`, or `classic` (the container-only detection of 26.2.2). Big finds are reported once as a **stash** (Meteor waypoint, optionally a Xaero's Minimap waypoint, Discord); small finds such as a lone shulker box are reported as a **hint**. Finds of this session are outlined in the world (Stash ESP). `.sh diag` shows what the scan saw and why candidates were rejected.
- **ESP helpers** (off by default): `dropped-item-esp` (valuable items on the ground), `mob-gear-esp` (mobs with player gear) and `tunnel-esp` (shafts, tunnels and staircases dug by players).
- **Chunk analysis:** `NewerNewChunks` marks new and old chunks and lets the flight follow chunk trails; `old-chunk-notifier` tells you when you reach old terrain; `slime-chunks` marks slime chunks.
- **Seed structure locator:** with the world seed of a server (`.sh seed <seed>`, the optional SeedCracker X mod, or singleplayer), containers inside villages, ancient cities, trial chambers, bastions, fortresses, End cities, temples, shipwrecks and other vanilla structures are no longer reported as stashes, and thin or oversized container clusters outside them are no longer thrown away. See [How it works](#how-it-works).
- **More base signals:** `activated-spawner-detector` (spawners a player has been near), `stacked-minecarts` (hidden minecart storage), `cave-disturbance-detector` (blocks broken in cave air) and `chest-index` (searchable record of container contents per server).
- **Unattended runs:** `auto-elytra-repair` (spare elytra or landing + XP bottles), `stuck-detector`, `altitude-loss-detector`, `auto-firework`, landing on low rockets, plus `player-alarms`, `online-player-activity` and `auto-logout`.
- **Notifications:** Discord webhook messages for finds, players, deaths, repairs, landings and disconnects, and a HUD element with the flight status.

## Requirements

- Minecraft **26.3** with [Fabric Loader](https://fabricmc.net/)
- [Meteor Client](https://meteorclient.com/) for 26.3
- Java **25**
- *(Optional)* [Baritone](https://github.com/MeteorDevelopment/baritone) for 26.3 (the Meteor fork), for obstacle-aware pathfinding
- *(Optional)* [Xaero's Minimap](https://modrinth.com/mod/xaeros-minimap) for 26.3, to get stash waypoints on the minimap and Xaero's World Map too (`save-to-xaero`)
- *(Optional)* [SeedCracker X](https://github.com/19MisterX98/SeedcrackerX), to hand its cracked world seed to the seed structure locator (see [How it works](#how-it-works))

Fabric API is **not** required.

## Installation

1. Download the latest `.jar` from the [Releases](https://github.com/omtoi101/Stash-Hunter/releases) page. The **Dev Build** (`snapshot`) release there is rebuilt from every push to `main` and may be ahead of the last numbered release.
2. Put it into your `mods` folder next to Meteor Client.
3. *(Optional)* Add the Baritone mod as well. Without it, Stash-Hunter uses its built-in flight controller.
4. Start Minecraft with Fabric. The modules appear in Meteor's **Stash-Hunter** category.

## Quick start

1. **Equip an elytra.** The flight refuses to start without one.
2. **Optional:** Enable `auto-elytra-repair` for long runs. It needs a **Mending** elytra and **XP bottles** in your inventory (see [Auto Elytra Repair](#auto-elytra-repair)).
3. **Enable `NewerNewChunks`** if you want the bot to follow chunk trails.
4. Paste your **Discord webhook URL** into the `stash-hunter` module's `discord-webhook-url` setting. You can skip this step; without a URL, finds still show up in chat and as waypoints. Hints only go to Discord with `discord-hints` on.
5. **Optional:** pick a `sensitivity`. The default `normal` reports stashes and hints; `classic` behaves exactly like 26.2.2 (containers only, no hints).
6. Get airborne and start scanning, for example a 20,000 × 20,000 area centred on you:

   ```
   .sh start ~-10000 ~-10000 ~10000 ~10000 200
   ```

The command enables the `stash-hunter` module and Meteor's ElytraFly if they are off. Use `.sh status` to check progress, `.sh diag` to see what the scan found and rejected, and `.sh pause` / `.sh resume` to take a break.

## How it works

**Flight pattern.** The area is split into north-south strips (`stripWidth` blocks apart). The bot flies them back and forth at `flight-altitude`, like a lawnmower. Steering is done by Baritone's elytra pathing when it is installed and `use-baritone-pathing` is on, otherwise by the built-in controller.

**Chunk trails.** While `NewerNewChunks` is active, the bot looks at the new chunks around it:

- If they form a line or a consistent direction (a likely player trail), it follows that trail for up to 30 seconds.
- A single new chunk straight ahead without a clear trail is avoided.

After each detour it returns to its strips. Chunks the server hasn't sent yet are no reason to leave a strip: the bot flies on and scans them once they arrive.

**Scanning.** Every `scan-interval` ticks the addon scans a cylinder of `scan-radius` blocks around the player over the **full world height**, so stashes far below the flight altitude are found too. Each chunk is read once when it loads and again only when a stash block in it changes or after a minute, so a large radius stays cheap. A chunk that was inside the radius before the server sent it is scanned as soon as it arrives, even if the bot has flown on by then. If chunks never arrive (the server is too slow for your flight speed, or its view distance is smaller than `scan-radius`), the chat warns you at most every 10 minutes, because those spots stay unscanned.

**Signals and score.** The scan turns everything it sees into *signals*, each with a weight. A candidate (a group of signals close together) is rated by a score:

- Shulker boxes, ender chests and containers count **per block**.
- Each kind of trace and weak trace counts **once per candidate**, however many blocks of it there are: a concrete wall, a beacon pyramid of diamond blocks or a 3×3 portal is one trace. The blocks of an open portal and its obsidian frame together are one portal trace.
- Weak traces together add at most 4.

| Kind | Signals | Weight |
| --- | --- | --- |
| Strong | shulker box, ender chest | 10 |
| Container | chest, trapped chest, barrel | 2 |
| Container | hopper, dispenser, dropper, furnace (all kinds) | 1 |
| Trace | written sign, unnatural block (concrete, some heads, mineral storage blocks such as diamond or netherite, ...), open portal, obsidian portal frame, build above Y 260 / on the Nether roof, decorated pot holding an item, item frame with an item, named entity, traded villager, animal with a chest, activated spawner, cave disturbance | 3 |
| Trace | placed bedrock, stacked minecarts, beacon, conduit | 4 |
| Weak trace | bed, crafting table, anvil, enchanting table, brewing stand, boat, chest minecart, mob with player gear, spawner (only with `include-spawners`) | 1 (all weak traces together at most 4) |

Natural look-alikes are ignored: skeleton and wither skeleton skulls, dragon heads and waxed copper (ancient cities, fortresses, End ships, trial chambers), natural bedrock, End gateways and item frames holding an elytra (End ships). A solid obsidian wall or block is no portal frame. Each group of traces can be switched off in the **Signals** settings group.

How many points a report needs depends on `sensitivity`:

| `sensitivity` | Hint | Stash | Containers for a stash |
| --- | --- | --- | --- |
| `classic` | no hints | containers only, exactly like 26.2.2 | `block-detection-threshold` |
| `normal` (default) | score 6 | score 25 | `block-detection-threshold`, at most 6 |
| `sensitive` | score 4 | score 15 | `block-detection-threshold`, at most 4 |

- **Hint:** a strong signal (even a single shulker box or ender chest), or at least two **different** kinds of signals including a trace, with a score at or above the hint score. One kind of trace alone never makes a hint (a lone portal, an end portal, a concrete wall, a Nether roof highway), and containers or weak traces alone never do either, so villages and mineshafts stay quiet. A written sign next to a bed and a chest is a hint (3 + 1 + 2 = 6).
- **Stash:** enough containers (shulker boxes and ender chests count as containers too) in a stash-shaped group, or a score at or above the stash score with at least one trace. Three shulker boxes are a hint; ten shulker boxes close together are a stash. Because each kind of trace counts once, a stash by score alone needs many different traces together (for example placed bedrock, a beacon, stacked minecarts, signs, an item frame, named mobs ...).
- **Classic:** with `sensitivity` `classic` only `block-detection-threshold` decides, and `storage-only-mode` still switches between storage blocks only (default) and all base blocks (furnaces, brewing stands, enchanting tables, anvils, crafting tables, beacons, conduits, hoppers, dispensers, droppers, beds). In the other modes `storage-only-mode` has no effect.

**Clustering and filtering.** The filters below apply to the containers of a candidate; shulker boxes, ender chests and traces are not filtered out by them.

- Found containers are grouped into clusters. Neighbouring blocks may be up to `max-cluster-distance` apart, and one cluster is at most `max-cluster-size` across.
- A group of containers counts if it reaches the container threshold and passes the filters: `max-volume-threshold`, `min-density-threshold` and, if enabled, `filter-natural-structures`.
- A cluster that is too big or too sparse is not simply dropped: it is split into tighter groups, and a group that still has enough blocks and passes the filters is reported. So a stash hidden in or next to a natural structure, or a base with a few chests far away from its storage room, is still found.
- These filters are heuristics. Structure loot (dungeons, mineshafts, villages) can still be reported now and then.

**Seed structure locator.** Servers don't send the world seed, but with it the addon can calculate where vanilla structures generate. The seed comes from `.sh seed <seed>` (manual), from SeedCracker X, or from the world itself in singleplayer; in that order of priority, stored per server (see [Files it creates](#files-it-creates)). It never leaves your computer: it is not sent to Discord, not written to the log or the diagnostics log, and only printed in chat by `.sh seed show`. Minecraft also writes chat lines to `logs/latest.log`, so after `.sh seed show` don't share that log. Setup: run `.sh seed <seed>` once per server, or install [SeedCracker X](https://github.com/19MisterX98/SeedcrackerX) and let it crack the seed ("World seed received from SeedCracker X" in chat).

- **Filter:** a container inside a structure is dropped, with the structure as the reason (`structure (seed)` in `.sh diag`, for example `structure (seed): 3 (village 2, ancient city 1)`). It applies to villages, ancient cities, trial chambers, strongholds, woodland mansions, pillager outposts, desert pyramids, jungle temples, shipwrecks, buried treasure, igloos, ocean ruins, ruined portals, Nether fortresses, bastions and End cities. Shulker boxes, ender chests and traces are never filtered, so a shulker box in a village is still a hint. Mineshafts are calculated but never filter containers, because their loot lies in chest minecarts, not chests.
- **Unconfirmed structures:** a structure only filters once the addon has seen its start chunk and the biome there fits (woodland mansions and End cities also need terrain at y 60 or higher there, as in vanilla). A structure it never saw, or a start chunk that `NewerNewChunks` (active) knows as old generation (before 1.18), filters nothing. Strongholds are the exception: vanilla always generates them, so they filter without a seen start chunk, within 176 blocks of the ring position and up to y 70.
- **Relax:** with `relax-with-seed` and `use-seed-structures` on, a container group outside every structure may be four times bigger (`max-volume-threshold`) and four times sparser (`min-density-threshold`), unless an unconfirmed structure is nearby. So a spread-out storage room is reported with the seed and not without.
- **Self-check:** after at least 10 judged structures, if fewer than 30 % show loot (a container in the structure's area that is not a dungeon chest; for fortresses also a spawner; mineshafts are not judged), the seed's structures don't match the server (wrong seed, other version, custom generation). The chat says `World seed placement does not match this server - seed structure filter turned off.` and the filter stays off for this server until `.sh seed clear` or a new seed.
- Only in `normal` and `sensitive`. `classic` stays as in 26.2.2, without seed filter and relax. With `filter-natural-structures` off nothing is filtered either.

**Reporting.**

- Each stash or hint is reported once. Another cluster within `report-dedupe-radius` of a reported one, or of an existing stash or hint waypoint, is not reported again.
- **Stash:** you get a chat message (`Stash Found at: ...`), a Discord message and a Meteor waypoint named `<count> Blocks at <x, y, z>` in the current dimension. A stash found only by its container count and with a density below `notification-density-threshold` is only mentioned in chat; a stash that also reaches the stash score is always announced.
- **Hint:** a chat message (`Hint: <what> at <x, y, z> (<dimension>)`) and a Meteor waypoint named `Hint: <what> at <x, y, z>`, and with `discord-hints` on also a Discord message (*Stash Hint*, without `@everyone`). The Stash ESP outlines hints in yellow.
- **Hint to stash:** if a later scan finds more at the place of a hint and it now qualifies as a stash, you get **"Stash Updated"** (chat and Discord) and the hint waypoint is replaced by the stash waypoint, even in a later session. A stash is never downgraded to a hint.
- With `save-to-xaero` on and Xaero's Minimap installed, the same waypoint (gold, symbol `S`) is also added to Xaero's current waypoint set. Xaero's World Map reads the minimap's waypoints each time it is opened, so it shows there as well.
- If a stash was first seen only in part and a later scan finds it with at least 3 and 20 % more blocks, a **"Stash Updated"** report also follows (chat and Discord, without `@everyone`) and both waypoints move to the new centre. Two reported halves that turn out to be one stash are merged.
- **Stash ESP:** the containers of every stash and hint found this session are outlined in the world (see [Stash ESP settings](#stash-esp)). Containers broken since are no longer drawn.

**Diagnostics.** `.sh diag` prints what the scan did in the current period (a flight, or the time standing since the module was enabled or the last flight ended) and in the whole session: chunks scanned and never loaded, signals per category, candidates rejected per reason (low score, structure shape, structure (seed), dungeon, spawner, already reported), hints and stashes. A cluster that the seed filter removed completely is listed here with its structures. When a flight ends, its summary is printed in chat; a landing for `auto-elytra-repair` does not end the flight period. Every rejected candidate is also written to a log file (see [Files it creates](#files-it-creates)). When a flight starts and your render distance reaches well beyond `scan-radius`, the chat suggests a larger radius.

**Staying alive.** The flight is paused automatically (and saved, so `.sh resume` continues it) when you die, change dimension or leave the server. If the elytra breaks or goes missing and isn't replaced or repaired in time, the bot sends an "Out of Elytras" notification and disconnects, instead of falling.

## Commands

`.stashhunter` can be shortened to `.sh`.

| Command | What it does |
| --- | --- |
| `.sh start <x1> <z1> <x2> <z2> [stripWidth]` | Scans the rectangle between the two corners. |
| `.sh spiral [<x> <z>] <radius> [gap]` | Scans a square spiral outward from your position (or from `x z`; `~` works) up to `radius` blocks (50-25000), rings `gap` blocks apart (50-500; default twice `scan-radius`, i.e. 128). The flight stays inside the radius and stops at the last ring the scan needs to reach it. Shows the flight path in km and warns if `gap` leaves unscanned bands. Pause/resume like `start`. Example: `.sh spiral 3000`. |
| `.sh stop` | Stops the current flight. |
| `.sh pause` | Stops the flight and saves it as a trip. |
| `.sh resume [name\|timestamp]` | Continues the latest saved trip, or the one with the given name or timestamp. A completed trip isn't flown again. |
| `.sh name <name>` | Names the running flight's trip (or the latest saved one), e.g. `.sh name north of spawn`. Named trips can be resumed by name and are kept until you delete them; the name stays through every pause and resume. Names are unique, up to 32 characters and not just digits. |
| `.sh delete <name\|timestamp>` | Deletes a saved trip (not the running flight's). |
| `.sh list` | Lists the saved trips, newest first, with name, progress (waypoint and percent of the flight path, or *complete*), path length and when they were saved. Only the 20 newest unnamed trips are kept; a flight that is paused again replaces its own entry. |
| `.sh status` | Shows the status, the current waypoint, the current target and the progress along the flight path in km. |
| `.sh altitude [y]` | Shows or sets the flight altitude (100-400). A running flight moves its remaining waypoints to the new height; resumed trips also use the current value. |
| `.sh repair` | Shows the Auto Elytra Repair state and your elytra's durability. |
| `.sh repair toggle` | Turns Auto Elytra Repair on or off. |
| `.sh diag` | Shows the scan diagnostics: chunks scanned and never loaded, signals per category, rejected candidates per reason, hints and stashes, for the current period and the session. |
| `.sh seed` | Shows where this server's world seed comes from (`manual`, `SeedCracker X` or `singleplayer`) and whether the seed structure filter is on or off (with the reason), without printing the seed. |
| `.sh seed show` | Prints the seed in chat. Minecraft also writes chat lines to `logs/latest.log`, so don't share that log afterwards. |
| `.sh seed <seed>` | Sets the seed of the current server, as a number or as text (hashed like the Create World screen). It also applies to chunks that are already loaded. |
| `.sh seed clear` | Forgets the seed of the current server and turns the filter on again if the self-check had turned it off. In singleplayer the world's own seed still applies afterwards. |
| `.sh loot` | Starts `storage-looter` (turns the module on), or resumes a paused run. It loots the nearest stash this session found within `loot-radius`, otherwise all containers within `loot-radius`. Refuses to start without an ender chest (in your inventory or next to you) and while a stranger is nearby. |
| `.sh help` | Prints a short command reference in chat. |
| `.clear-stashes` | Forgets the already reported stashes of the current server (also on disk), so they can be reported again. Existing stash waypoints still prevent a repeat report until you delete them. |
| `.clear-players` | Forgets the recently reported players, so they are reported again. |
| `.chest-index` | Shows how many containers the `chest-index` module has recorded on this server. |
| `.chest-index search <item>` | Lists the 10 indexed containers with the most items whose id contains `<item>` (e.g. `diamond`, `totem`, `elytra`), shulker box contents included, with position and dimension. All finds are outlined in the world for `highlight-seconds`. Click the coordinates: with Baritone, it walks next to the container (like `#goto`) and, with `open-after-walk`, opens it on arrival; without Baritone or for another dimension, they are copied to the clipboard. Click `[+waypoint]` to add a Meteor waypoint for the container (named like `64x diamond (chest-index)`; a second click adds no duplicate). |
| `.chest-index shulker <name>` | Same for shulker boxes whose custom name contains `<name>` (case doesn't matter), e.g. `kit`. |
| `.chest-index clear` | Forgets every indexed container of this server (also on disk). |
| `.chest-index gui` | Opens the chest index window: a searchable table of everything recorded on this server (item or shulker name, *Shulkers only*, *This dimension only*, sort by count, distance or item; up to 500 rows). Per row: *Go* (Baritone walks next to the container, or the coordinates are copied), *Waypoint* and *Delete* (removes the container from the index until it is opened again). Also bound to `gui-key`. |

### `start` in detail

- **Corners** can be given in three forms:
  - **Absolute:** `1000 5000`
  - **Relative to your position:** `~ ~`
  - **Relative with an offset:** `~-5000 ~2500`
- **Area size:** each side must be between 100 and 50,000 blocks.
- **`stripWidth`:** must be between 50 and 500. The default is 128. Smaller strips leave fewer gaps but take longer.

```
.sh start 1000 1000 5000 5000 150          # absolute coordinates
.sh start ~ ~ ~4000 ~4000 150               # from your position towards +X/+Z
.sh start ~-2000 ~-2000 ~2000 ~2000 120     # 4,000 × 4,000 around you
```

## Modules and settings

All modules are in Meteor's **Stash-Hunter** category.

### Stash Hunter (`stash-hunter`)

Scans for stashes, drives the flight and sends the notifications. It must be enabled for a flight to move; `.sh start` and `.sh resume` enable it for you.

| Setting | Description | Default |
| --- | --- | --- |
| `discord-webhook-url` | Discord webhook for all notifications of this module. | *(empty)* |
| `sensitivity` | `classic`: only containers and `block-detection-threshold`, like 26.2.2, no hints. `normal`: also traces and small finds such as one shulker box, reported as hints. `sensitive`: lower hint and stash scores (see [How it works](#how-it-works)). | normal |
| `discord-hints` | Also send hints to Discord. Stashes are always sent. Hidden in `classic`. | false |
| `block-detection-threshold` | Containers needed for a stash. In `normal` at most 6, in `sensitive` at most 4 are needed; `classic` uses the value as is. | 10 |
| `scan-radius` | Horizontal scan radius in blocks; the scan always covers the full world height. | 64 |
| `storage-only-mode` | Only look for storage containers, or all base blocks when off. Only in `classic` sensitivity. | true |
| `max-volume-threshold` | Clusters with a larger bounding box are split into tighter groups; a group that is still larger counts as a natural structure. | 5000 |
| `filter-natural-structures` | Apply the natural-structure filters (volume, density, and the structure filter below). | true |
| `structure-filter-radius` | With `activated-spawner-detector` on: ignore clusters whose center is within this many blocks of a natural-structure spawner (dungeon, mineshaft, trial chamber, ...). Spawners with blocks placed/removed around them (farms) don't count. 0 = off; 6-8 covers dungeon chests. | 0 |
| `use-seed-structures` | Use the world seed (`.sh seed`, SeedCracker X, singleplayer) to drop containers inside vanilla structures. Only in `normal` and `sensitive`, and with `filter-natural-structures` on. | true |
| `relax-with-seed` | With a world seed, allow bigger (x4) and sparser (/4) container groups, unless an unconfirmed structure is nearby. Needs `use-seed-structures` on. Only in `normal` and `sensitive`, and with `filter-natural-structures` on. | true |
| `include-spawners` | Also count mob spawners as weak traces (spawner farms are a base signal). A plain dungeon (spawner + up to two chests) is still ignored while `filter-natural-structures` is on. | false |
| `min-density-threshold` | Minimum blocks per bounding-box volume for a cluster to count. Sparser clusters are split like oversized ones. | 0.002 |
| `notification-density-threshold` | Minimum density for a Discord message and waypoint of a stash found by its container count alone. 0 reports every find. | 0.005 |
| `max-cluster-distance` | Maximum distance between neighbouring blocks of one cluster. | 30 |
| `max-cluster-size` | Maximum diameter of one cluster, so neighbouring stashes aren't merged. | 64 |
| `report-dedupe-radius` | A stash this close to a reported one or to a stash waypoint isn't reported again. | 48 |
| `save-to-xaero` | Also add each stash waypoint to Xaero's Minimap (current waypoint set of the current server and dimension). No effect without Xaero's Minimap. | false |
| `flight-altitude` | Y level to fly at (100-400, also `.sh altitude <y>`). Changing it during a flight applies to the remaining waypoints. | 160 |
| `scan-interval` | Longest wait between scans in ticks (20 ticks = 1 second, max 1200). | 40 |
| `scan-by-distance` | Also scan after flying half the scan radius since the last scan, so fast flight leaves no gaps. | true |
| `scan-only-while-flying` | Only scan while a flight (`.sh start`/`spiral`/`resume`) runs. Off: also works as a standing scanner. | false |
| `player-detection` | Report other players nearby. | true |
| `player-detection-radius` | Distance in blocks for `player-detection`. | 100 |
| `player-report-cooldown` | Minutes before the same player is reported again. | 5 |
| `notify-on-death` | Notify on death and respawn. | true |
| `notify-on-completion` | Notify when an area is fully scanned. | true |
| `notify-on-disconnect` | Notify when you leave or lose the server. | true |
| `mention-everyone` | Ping `@everyone` for stash finds, deaths, disconnects and other important messages. | false |
| `use-baritone-pathing` | Let Baritone steer when it is installed. No effect without Baritone. | true |
| `land-after-completion` | After the area is scanned, let Baritone's elytra pathing land on a safe spot near the last waypoint. Without Baritone you keep gliding (a chat hint says so). `.sh stop` cancels the landing. | false |
| `land-on-low-fireworks` | With Baritone flight: once the rockets in your inventory drop to `low-firework-threshold`, the scan is saved as a trip and Baritone lands on a safe spot about 64 blocks ahead. Restock and `.sh resume`. Without Baritone, ElytraFly needs no rockets, so nothing happens. | true |
| `low-firework-threshold` | Rocket count (whole inventory) that triggers the landing. | 8 |

#### Signals

Settings group **Signals** of the same module, hidden in `classic` sensitivity (classic only looks at containers). Chests, barrels, other containers, shulker boxes and ender chests always count; each group of traces can be switched off. All are on by default.

| Setting | Traces it covers |
| --- | --- |
| `signs` | Signs with text. |
| `unnatural-blocks` | Blocks that never generate naturally (concrete, some heads, mineral storage blocks (diamond, emerald, netherite, lapis, redstone block), beacons, conduits) and decorated pots holding an item. |
| `portals` | Open nether/end portals and obsidian portal frames. |
| `high-builds` | Blocks above Y 260 in the Overworld and on the Nether roof. |
| `bedrock` | Bedrock outside the natural layers. |
| `entities` | Item frames with items, named entities, traded villagers, animals with chests, boats, chest minecarts and mobs with player gear. |
| `other-modules` | Findings of `activated-spawner-detector`, `stacked-minecarts` and `cave-disturbance-detector` while they are on. |
| `base-blocks` | Beds, crafting tables, anvils, enchanting tables, brewing stands, and spawners with `include-spawners`. |

#### Stash ESP

Settings group **Stash ESP** of the same module. It only draws stashes and hints reported in the current session.

| Setting | Description | Default |
| --- | --- | --- |
| `render-stashes` | Outline the containers of found stashes and hints (hints without containers: their signals). | true |
| `stash-render-distance` | Maximum distance in blocks at which stashes are drawn (16-512). | 128 |
| `stash-shape-mode`, `stash-side-color`, `stash-line-color` | Look of the stash outlines; the line colour is also used for the bounding box and the tracer. | Both, green |
| `hint-side-color`, `hint-line-color` | Look of the hint outlines, their bounding box and tracer. | yellow |
| `stash-bounding-box` | Also draw one box around all containers of a stash. | false |
| `stash-tracers` | Draw a tracer to the nearest found stash or hint. | false |

### Dropped Item ESP (`dropped-item-esp`)

Outlines chosen items lying on the ground, for example gear dropped at a death spot or left behind in a base. It only highlights; it adds no signal to the score, because items also lie around after every death.

| Setting | Description | Default |
| --- | --- | --- |
| `items` | Items to highlight. | netherite and diamond armour and tools, elytra, totem of undying, shulker box, end crystal |
| `render-distance` | Only items within this many blocks are highlighted. | 256 |
| `shape-mode`, `side-color`, `line-color` | Look of the boxes. | Both, amber |
| `tracers` | Tracers to the items. | false |

### Mob Gear ESP (`mob-gear-esp`)

Outlines mobs that wear or hold gear that looks like a player's, a sign that a base or a death spot is nearby. Such mobs also count as weak traces for the score, but through `stash-hunter`'s own entity scan (group `entities`), with or without this module, so a mob is never counted twice.

| Setting | Description | Default |
| --- | --- | --- |
| `render-distance` | Only mobs within this many blocks are highlighted. | 256 |
| `shape-mode`, `side-color`, `line-color` | Look of the boxes. | Both, pink |
| `tracers` | Tracers to the mobs. | false |

### Tunnel ESP (`tunnel-esp`)

Outlines 1x1 shafts, 2-3 high tunnels and staircases, the shapes players dig. It only highlights; it adds no signal to the score, because caves produce too many false hits. Chunks are scanned when they load or change, a few per tick, so the cost per tick stays small (`chunks-per-tick`).

| Setting | Description | Default |
| --- | --- | --- |
| `min-hole-depth` | Minimum depth of a 1x1 shaft. | 4 |
| `min-tunnel-length` | Minimum length of a 2-3 high tunnel. | 3 |
| `min-stair-steps` | Minimum number of steps of a staircase. | 3 |
| `scan-radius` | Radius in chunks around you that is scanned and drawn. | 4 |
| `chunks-per-tick` | Maximum number of chunks scanned per tick. Lower is smoother. | 1 |
| `holes`, `tunnels`, `stairs` | Which shapes to show. | on, on, on |
| `shape-mode`, `side-opacity` | Look of the boxes. | Both, 40 |
| `hole-color`, `tunnel-color`, `stair-color` | Colours of shafts, tunnels and staircases. | red, blue, green |
| `tracers` | Tracers to shafts, tunnels and staircases. | false |

### Auto Elytra Repair (`auto-elytra-repair`)

When the elytra's remaining durability drops to `repair-threshold`, the module first looks for a spare elytra in your inventory with more durability than that (`swap-to-spare`) and puts it on - no stop needed. Without a spare it lands and repairs on the ground, never in the air:

1. It pauses the flight (Baritone included) and sinks straight down with Meteor's **ElytraFly** (Vanilla mode, as if you held sneak, at its `vertical-speed`). If the ground below is unsafe (water, lava, fire, magma, cactus, powder snow, or no ground at all as in the End), it glides forward until it is over safe ground.
2. On the ground, Meteor's **AutoEXP** throws XP bottles until the elytra is repaired. AutoEXP stops at its own `max-threshold` (80 % by default), which is enough to continue.
3. It resumes the flight. With Baritone, Baritone takes off by itself (rockets needed) and climbs back to cruise altitude on its way to the next waypoint. Without Baritone, the module first climbs back to `flight-altitude` with ElytraFly (holding jump).

If the bot is already standing on the ground (for example after a Baritone landing), it repairs right away.

**What you need:**
- A **Mending** elytra
- **XP bottles** anywhere in your inventory

**When it gives up:**
- **No XP bottles or no Mending:** the repair does not start. With Baritone flight the scan is saved and Baritone lands on a safe spot nearby (`.sh resume` later); otherwise the bot sinks to safe ground itself and pauses the flight there.
- **No safe ground within 90 seconds:** the bot disconnects.
- **Elytra about to break (≤ 10 durability) during the descent:** it keeps sinking if it reaches the ground before the elytra gives out, otherwise the bot disconnects rather than risk a fall. During a Baritone landing it disconnects.
- **On the ground, no progress for 5 seconds or `repair-timeout` reached:** if the elytra is above the threshold, the flight resumes. Otherwise the flight stays paused on the ground (Discord message); restock and `.sh resume`.
- **The climb without Baritone doesn't reach `flight-altitude` within 60 seconds:** the flight resumes from where it is.

| Setting | Description | Default |
| --- | --- | --- |
| `repair-threshold` | Remaining durability that starts a repair (minimum 30). The descent uses about 1 durability per second (roughly 10 seconds from the default `flight-altitude` of 160 with ElytraFly's default `vertical-speed`), so raise it if you fly high or with a low `vertical-speed`. | 50 |
| `swap-to-spare` | Put on a spare elytra from the inventory (above `repair-threshold`) instead of landing to repair. | true |
| `notify-repairs` | Send Discord messages about repairs. | true |
| `repair-timeout` | Maximum time for the repair on the ground, in seconds. | 300 |
| `debug-mode` | Print detailed progress in chat. | false |

### Stuck Detector (`stuck-detector`)

Detects elytra rubber-banding: you are gliding but haven't moved for `detection-threshold` seconds. With `auto-fix` on, it tries these steps in order:

1. It toggles ElytraFly off and on.
2. If you still haven't moved after 2 seconds, it stops gliding and briefly holds jump.

Stopping the glide only happens within 4 blocks of the ground (or water), so a fix never drops you from cruise altitude. Higher up, the flight controller takes over. It also pauses during an elytra repair and treats a Baritone landing as normal, not as being stuck.

| Setting | Description | Default |
| --- | --- | --- |
| `discord-webhook-url` | Webhook for stuck notifications; can differ from the main one. | *(empty)* |
| `detection-threshold` | Seconds without movement before you count as stuck. | 3 |
| `auto-fix` | Try to fix it automatically. | true |

### Altitude Loss Detector (`altitude-loss-detector`)

Notices when you drop faster than `altitude-drop-threshold` blocks per second while gliding or while the bot is flying, for example when the elytra closed. It holds jump for 5 seconds to redeploy the elytra. Deliberate descents don't count: a Baritone landing and the descent of an elytra repair.

| Setting | Description | Default |
| --- | --- | --- |
| `altitude-drop-threshold` | Blocks lost within one second that trigger it. | 10 |
| `auto-fix` | Hold jump to recover. | true |
| `discord` | Send a message to the Stash-Hunter webhook when a drop is detected. | false |
| `discord-cooldown` | Minimum seconds between two Discord messages. | 60 |

### NewerNewChunks (`NewerNewChunks`)

Marks chunks as new (generated recently) or old (visited before), based on what the server sends. It renders them as coloured overlays and provides the data for the trail following. The module's settings page also has a **DELETE CHUNK DATA** button that deletes the saved data for the current dimension. You have to press it twice within 5 seconds.

| Setting | Description | Default |
| --- | --- | --- |
| `PaletteExploit` | Detect new chunks from the order of the chunk section palettes (freshly generated sections still list air first). Works in all dimensions; chunks without a usable section stay unmarked. Servers on 1.18+ only; servers that rewrite palettes (some anti-xray plugins) can confuse it. | true |
| `Detection for chunks that haven't been explored since <=1.17` | Mark chunks that are being upgraded from an old version. Needs `PaletteExploit`. | true |
| `Pre 1.17 Overworld OldChunk Detector` | Mark Overworld chunks generated before 1.17 (by their blocks). | true |
| `Pre 1.16 Nether OldChunk Detector` | Mark Nether chunks generated before 1.16 (missing newer Nether blocks). | true |
| `Pre 1.13 End OldChunk Detector` | Mark End chunks generated in old versions (heuristic). | true |
| `Chunk Detection Mode` | `Normal`, `IgnoreBlockExploit` or `BlockExploitMode`. The non-normal modes are for old servers whose build limits were raised. | Normal |
| `dynamic-trail-detection` | Let the flight follow trails of new chunks. | true |
| `LiquidExploit` | Estimate new chunks from flowing liquids. | false |
| `BlockUpdateExploit` | Estimate new chunks from block updates (may include old chunks; use `BlockExploitMode`). | false |
| `RemoveOnModuleDisabled` | Clear the cached chunks when the module is disabled. | true |
| `RemoveOnLeaveWorldOrChangeDimensions` | Clear the cached chunks when leaving the world or changing dimension. | true |
| `RemoveOutsideRenderDistance` | Drop cached chunks outside the render distance below. | false |
| `SaveChunkData` | Save detected chunks to disk. | true |
| `LoadChunkData` | Load saved chunks when the module is enabled. | true |
| `AutoReloadChunks` | Reload the saved chunks periodically. | false |
| `AutoReloadDelayInSeconds` | Delay for `AutoReloadChunks`. | 60 |
| `Render-Distance(Chunks)` | How far (in chunks) the overlays are drawn. | 64 |
| `render-height` | Y level at which the overlays are drawn. | 0 |
| `shape-mode` | Draw sides, lines or both. | Both |

Colours (sides / lines) can be set separately for each chunk type:

| Chunk type | Default colour |
| --- | --- |
| New chunks | red |
| Block-exploit chunks | blue |
| Old chunks | green |
| Chunks being updated from ≤ 1.17 | yellow |
| Chunks from old versions | yellow-green |

### Slime Chunks (`slime-chunks`)

Marks slime chunks around you in the Overworld as green squares. In Java Edition they depend on the world seed, which servers don't send: in singleplayer the module uses the real seed, in multiplayer it uses the seed of the current server from `.sh seed <seed>` or SeedCracker X (without one it says `No world seed - use .sh seed <seed>`).

| Setting | Description | Default |
| --- | --- | --- |
| `radius` | How many chunks around you to mark. | 16 |
| `render-height` | Height of the squares. Slimes spawn below y=40. | 40 |
| `shape-mode`, `side-color`, `line-color` | Look of the squares. | Both, green |

The old `world-seed` setting is gone from the settings. If you had entered a value, it is assigned to the first multiplayer server you join without a stored seed (chat: `Assigned the old slime-chunks world-seed to <server>.`) and then cleared; singleplayer worlds use their real seed and are skipped.

### Old Chunk Notifier (`old-chunk-notifier`)

Tells you when you fly from new or unclassified terrain into chunks that NewerNewChunks marked as old, in chat and on Discord. Needs NewerNewChunks to be enabled. Only the step into an old area is reported, not every old chunk.

| Setting | Description | Default |
| --- | --- | --- |
| `include-old-generation` | Also count chunks generated in an old Minecraft version. | on |
| `include-being-updated` | Also count chunks not explored since ≤ 1.17. | on |
| `cooldown` | Minimum seconds between two messages. | 60 |
| `discord` | Send the message to the webhook from `discord-webhook-url`. | on |

### Activated Spawner Detector (`activated-spawner-detector`)

Finds spawners that a player has already been near, from the chunk data the server sends. The mob type tells you the structure: dungeon (zombie, skeleton, spider), woodland mansion (spider on birch planks), mineshaft (cave spider), stronghold (silverfish), fortress (blaze), bastion (magma cube). Trial spawners count once a player has triggered them. Players often hide loot near such spawners, so the module also checks for storage within 16 blocks (14 for trial spawners). Optionally it marks amethyst geodes too. Works on its own, without the other modules. Ported from [PathSeeker](https://github.com/FaxHack/PathSeeker) (Apache-2.0).

| Setting | Description | Default |
| --- | --- | --- |
| `chat-feedback`, `display-coords` | Chat message per detection, with coordinates. | on, on |
| `stash-message`, `less-stash-spam` | Warn about possible stashes, only if storage is nearby. | on, on |
| `check-air-disturbances` | Also count untouched spawners if air and cave air are mixed around them (blocks placed and removed). | off |
| `ignore-geodes` | Skip that air check near geode blocks. | on |
| `storage-blocks` | Blocks that count as storage near a spawner (chest minecarts always count). | chest, barrel, hopper, dispenser |
| `deactivated-spawner-detector`, `torch-scan-distance` | Mark spawners with light blocks next to them in their own colour. | on, 1 |
| `dungeon`, `mineshaft`, `stronghold`, `fortress`, `bastion`, `woodland-mansion`, `trial-chamber`, `other-spawners` | One toggle per structure type. | on |
| `amethyst-geode` | Mark amethyst geodes (budding amethyst). | off |
| `structure-waypoints` | Create a Meteor waypoint for every structure with an activated spawner, named `<Type> structure @ x, y, z`. One per structure: spawners of a type closer than 16 (dungeon) to 96 blocks (mineshaft, stronghold, fortress) count as one. | off |
| `render-distance` | How far (in chunks) detections are checked and drawn. | 32 |
| `remove-outside-render-distance` | Forget detections farther away than that. | on |
| `less-render-spam` | Only draw the range box if storage is nearby. | on |
| `tracers`, `nearest-tracer-only` | Tracers to all detections or only the nearest. | on, off |
| `spawner-range-rendering` | Draw the spawner's activation range. | on |
| `shape-mode` and colours | Look of the boxes: spawner (red), trial spawner (orange), deactivated (magenta), geode (purple), range (light blue). | Both |

### Auto Firework (`auto-firework`)

**Automation, off by default.** Keeps up elytra speed with firework rockets: while gliding, when your forward speed (along your look direction) drops below `min-speed`, it uses a plain rocket from the offhand or hotbar (switching the hotbar slot briefly and back). Rockets with firework stars are never used, since they explode on you. It pauses while a screen is open, during Baritone's elytra flight (Baritone boosts on its own) and during the post-scan landing. It uses up rockets, and anti-cheat on some servers may flag automated item use.

| Setting | Description | Default |
| --- | --- | --- |
| `min-speed` | Fire below this forward speed, in blocks per second. | 20 |
| `use-delay` | Minimum ticks between two rockets. | 40 |
| `check-cooldown` | Ticks between two speed checks. | 5 |
| `only-when-flying` | Only fire during the Stash-Hunter scan flight. Off: during any elytra flight. | false |

### Online Player Activity (`online-player-activity`)

Watches the server's tab list and reports when other players join or leave, anywhere on the server. Only players shown in the tab list count (plugin NPCs and vanished players are not seen).

| Setting | Description | Default |
| --- | --- | --- |
| `chat` | Report joins and leaves in chat. | true |
| `count-only` | Only report the player count, without names. | false |
| `show-count` | Show the online count next to the module name. | true |
| `join-grace` | Seconds after joining or changing dimension in which changes aren't reported (tab list filling up). | 5 |
| `discord` | Send changes to the Stash-Hunter webhook; changes during the cooldown are sent together. | false |
| `discord-cooldown` | Minimum seconds between two Discord messages. | 60 |

### Player Alarms (`player-alarms`)

Plays a repeating local alarm while another player is within `radius`, for unattended runs. Only players inside render distance can be seen. For Discord messages use `player-detection` of the Stash Hunter module.

| Setting | Description | Default |
| --- | --- | --- |
| `radius` | Ring while a player is closer than this many blocks. | 100 |
| `sound` | Bell, Pling, Anvil, LevelUp or Orb. | Bell |
| `volume` | Alarm volume (also scaled by the game's sound sliders). | 1.0 |
| `repeat-interval` | Seconds between two rings while a player stays in range. | 3 |
| `ignore-friends` | Don't ring for Meteor friends. | true |
| `chat` | List the players in range whenever that set changes. | true |
| `action-bar` | Show the players in range in the action bar with every ring. | false |

### Auto Logout (`auto-logout`)

**Risky, off by default.** Disconnects when danger is detected. Some servers count this as combat logging - check the rules first. A running flight is paused and saved as a trip before disconnecting, so `.sh resume` continues it. Meteor's fake players (Blink, FakePlayer) are ignored.

| Setting | Description | Default |
| --- | --- | --- |
| `player-nearby` | Disconnect when another player comes within `radius`. | true |
| `radius` | Distance in blocks. | 32 |
| `ignore-friends` | Ignore Meteor friends. | true |
| `low-health` | Disconnect when health drops below `min-health`. | false |
| `min-health` | Threshold in half-hearts (20 = full health). | 10 |
| `discord` | Notify the Stash-Hunter webhook before disconnecting. | true |
| `disable-after-logout` | Turn the module off after it triggers, so reconnecting doesn't log out again at once. | true |

### Stacked Minecarts (`stacked-minecarts`)

Marks minecarts stacked in one spot. Stacked chest or hopper minecarts are a common way to hide storage, and stacks are easy to miss because they look like a single cart. Only loaded entities can be seen, i.e. within the server's entity range. Each new stack is reported once per world. Ported from [PathSeeker](https://github.com/FaxHack/PathSeeker) (Apache-2.0).

| Setting | Description | Default |
| --- | --- | --- |
| `detection-radius` | Maximum distance in blocks between carts of one stack. | 0.5 |
| `minimum-stack-size` | Minimum number of carts in one spot. | 2 |
| `storage-only` | Only count chest and hopper minecarts. | false |
| `chat-feedback` | Report each new stack in chat. | true |
| `discord` | Send each new stack to the Stash-Hunter webhook. | false |
| `render`, `shape-mode` and colours | Box on each stack, growing with its size (up to 2 blocks). | on, Both, red |
| `tracers` | Tracers to all stacks. | on |

### Chest Index (`chest-index`)

Records what chests, trapped chests, barrels and shulker boxes hold, including the contents of shulker boxes inside them, and keeps it per server in a JSON file (see [Files it creates](#files-it-creates)). Search it with `.chest-index search <item>` or in the window of `.chest-index gui`. The index loads when you first use it on a server and is saved while the module is off, too.

- **Auto-open:** standing still or walking, the module opens the nearest container in reach, reads it once the server has sent its contents and closes it again, then moves on to the next one. It pauses while a screen is open, while you sneak and during elytra flight (including a stash-hunter flight). Chests under a solid block can't be opened and are skipped. Containers it has opened, or given up on because nothing opened within 2 seconds, are not opened again until the module is toggled or you change dimension.
- **Containers you open yourself** are indexed too (also with `auto-open` off). They stay open, and the entry is updated while you take things out and once more when you close them.
- A double chest is one entry for both halves.
- **Walking to a search result:** a click on green coordinates sends Baritone next to the container. With `open-after-walk` the container is opened once Baritone arrives (after you close the chat), and it stays open like one you opened yourself. Nothing is opened if Baritone stops early (no path, `#stop`), after 3 minutes, or if you change dimension. Auto-open waits meanwhile.
- The index is saved every minute and when you leave the server (also with the module off) or turn the module off, on a background thread so a big index doesn't stutter.

| Setting | Description | Default |
| --- | --- | --- |
| `auto-open` | Open containers in reach automatically. Off: only index containers you open yourself. | true |
| `delay` | Ticks between two auto-opened containers. | 10 |
| `rotate` | Look at a container before opening it (some anti-cheats reject clicks on blocks you don't look at). | true |
| `skip-indexed` | Don't auto-open containers that are already in the index, also from earlier sessions. Turn off to refresh it. | true |
| `chat-feedback` | Report each indexed container in chat (item count, shulker boxes). | true |
| `open-after-walk` | Open a container once Baritone has walked to it after a click on a search result. Works with the module off, too (the container is then opened but not indexed). | false |
| `gui-key` | Key that opens the chest index window, same as `.chest-index gui`. Works with the module off, too. | none |
| `highlight-seconds` | How long `.chest-index search`/`shulker` outline the containers found. Works with the module off, too. | 60 |
| `highlight-shape`, `highlight-side-color`, `highlight-line-color` | How the found containers are drawn. | Both, cyan |
| `highlight-tracers` | Draw a line to each found container. | true |

### Storage Looter (`storage-looter`)

Loots a found stash. Start it with `.sh loot` or by turning the module on. It breaks the stash's shulker boxes and picks them up, takes the wanted items out of chests and barrels, packs loose loot into empty shulker boxes and puts every filled shulker box into your ender chest right away. Idea from PathSeeker (StorageLooter), no code taken. Off by default.

- **You need an ender chest** in your inventory or next to you. The looter sets it down itself if needed and leaves it standing; with `pickup-ender-chest` and a silk touch pickaxe in the hotbar it mines it again afterwards.
- **Your own items stay put:** only what came in during the run is packed or stored. Armor, offhand, your hotbar layout and your own filled shulker boxes are never touched; your own empty shulker boxes may serve as packing boxes (shulker boxes from the stash first).
- **Targets:** the nearest stash found this session within `loot-radius`, otherwise all containers within `loot-radius`. A double chest is emptied once. The chest index keeps what is left, and shulker boxes it broke are removed from it. While it runs, `chest-index` does not auto-open anything.
- **Walking:** with Baritone it walks to containers and drops (`use-baritone`). Without, it waits with `Walk closer to <x, y, z>` and goes on when you get there; shulker boxes are then only broken from at most 2 blocks away so the drop lands in reach.
- **Pause** (progress stays, `.sh loot` resumes and skips emptied containers): a player who isn't a Meteor friend within `player-pause-radius`, damage from an entity (fall damage does not count), or a shulker box drop it could not pick up. **Abort:** death, dimension change or disconnect. **Stop with a reason:** full ender chest (the shulker boxes stay in your inventory), no empty shulker box left.
- Keep `action-delay` at the default on servers with an anti-cheat.

| Setting | Description | Default |
| --- | --- | --- |
| `loot-mode` | `whitelist`: take only `loot-list`. `blacklist`: take everything except `ignore-list`. | whitelist |
| `loot-list` | Items taken in whitelist mode (shulker boxes, netherite and diamond gear and blocks, elytra, totems, golden apples, enchanted books, end crystals, beacons, nether stars). | see description |
| `ignore-list` | Items left behind in blacklist mode (dirt, stone types, gravel, sand, rotten flesh, bones and similar junk). | see description |
| `loot-radius` | Without a stash found nearby: loot all containers within this many blocks (4-128). | 32 |
| `action-delay` | Ticks between two inventory clicks, opens, placements or breaks (1-40). | 4 |
| `use-baritone` | Walk to containers and drops with Baritone. | true |
| `pickup-ender-chest` | Mine an ender chest the looter set down again (silk touch pickaxe in the hotbar). | false |
| `player-pause-radius` | Pause when a stranger comes this close (16-256). | 64 |
| `notify-discord` | Also send pause, stop, abort and finish messages to the Discord webhook. | false |

### Cave Disturbance Detector (`cave-disturbance-detector`)

Marks plain air among cave air. World generation fills some spaces with `cave_air`; a block a player breaks there (or places and removes again) becomes plain `air`. The module searches every chunk you receive for small groups of plain air that touch cave air and are otherwise closed in, and marks them.

- **Where it works:** Nether caves (above Y 31), mineshafts, strongholds and dungeons in any version, and all caves of overworld chunks generated in 1.13-1.17.
- **Where it can't work:** overworld caves generated since 1.18 (including everything below Y 0 outside mineshafts and other structures). They are plain air from the start, so there is no cave air to compare with.
- Large groups of plain air (a natural cave a mineshaft runs through, the sky above a ravine) are ignored, see `max-pocket-size`.
- Each area is reported once in chat; nearby disturbed chunks (48 blocks) don't repeat the message.

| Setting | Description | Default |
| --- | --- | --- |
| `min-air-blocks` | Plain-air blocks in cave air a chunk needs before it is reported. Higher: fewer false alarms, but single broken blocks are missed. | 2 |
| `max-pocket-size` | Largest group of connected plain-air blocks that still counts; bigger groups are natural caves. | 48 |
| `max-y` | Only search below this height. 128 covers the Nether's caves and mineshafts in badlands. | 128 |
| `chat-feedback` | Report disturbed areas in chat. | true |
| `render-distance` | Chunks from you in which detections are kept and rendered. | 32 |
| `shape-mode`, `side-color`, `line-color` | Box on each disturbed air block. | Both, orange |
| `tracers` | Line to each disturbed chunk. | false |

## Discord notifications

Create a webhook in your Discord server (*Server Settings → Integrations → Webhooks*) and paste its URL into `discord-webhook-url`. Depending on your settings, you receive:

| Notification | Sent when |
| --- | --- |
| **Stash Found** | A stash is found. Includes coordinates, sensitivity, dimension, signal count and score, volume, density, a rating, a per-block-type breakdown and the traces found with it. A stash found only by its container count needs a density of at least `notification-density-threshold`; below that it is only mentioned in chat. |
| **Stash Updated** | A reported stash turned out bigger, or a hint grew into a stash (see [Reporting](#how-it-works)). Names the earlier report and position. |
| **Stash Hint** | A hint is found (`discord-hints` on). Includes coordinates, dimension, score and all signals. |
| **Player Detected** | Another player comes within `player-detection-radius` (default 100 blocks). Includes name, coordinates and distance. |
| **Bot Died** / **Bot Respawned** | You die or respawn. Includes the location. |
| **Scanning Completed** | An area is fully scanned. |
| **Disconnected** | You leave or lose the server. |
| **Out of Elytras** | The elytra is gone and couldn't be repaired; the bot disconnects. |
| **Elytra Swapped** | A spare elytra was put on instead of repairing (`swap-to-spare`). |
| **Elytra Repair Started / Finished / Failed** | A repair runs (`notify-repairs`). *Failed - Paused* and *Impossible - Paused / Landing* mean the flight was saved and stopped on the ground or is landing; restock and `.sh resume`. **Elytra Landed - Paused** follows once such a landing without Baritone has reached the ground. |
| **Fireworks Low - Landing** / **Land Manually** | Rockets dropped to `low-firework-threshold` during a Baritone flight; the trip is saved. |
| **Flight Paused After Landing** | Baritone landed on its own and couldn't take off again (no rockets or 3 failed takeoffs); `.sh resume` continues. |
| **Elytra Stuck Detected** | Rubber-banding is detected (Stuck Detector's own webhook). |
| **Altitude Loss Detected** | A rapid drop (`altitude-loss-detector`, `discord` on). |
| **Old Chunks Entered** | You enter old chunks (Old Chunk Notifier). Includes chunk, coordinates and dimension. |
| **Stacked Minecarts** | A new minecart stack is found (`stacked-minecarts`, `discord` on). Includes count, coordinates and dimension. |
| **Online Player Activity** | Players joined or left the server (`online-player-activity`, `discord` on). |
| **Auto Logout** | `auto-logout` disconnected you (`discord` on). |

Pings are opt-in: `@everyone` is only used when `mention-everyone` is on, and then only for **Stash Found**, **Bot Died**, **Scanning Completed**, **Disconnected**, **Out of Elytras** and **Auto Logout**. **Stash Updated** and **Stash Hint** never ping. Rate limits and temporary Discord errors are retried automatically. While Discord is unreachable, at most 50 messages are queued.

## HUD

Add the **stash-hunter-status** element in Meteor's HUD editor. It shows the bot's status:

- **White:** idle.
- **Green:** flying. It then also shows `Flying to waypoint n/m` or `Trail Following`, the current target with its distance, and the waypoint progress.
- **Yellow:** the area is completed.

## Files it creates

| File | Content |
| --- | --- |
| `meteor-client/stash-hunter.properties` | Addon configuration (also stored in Meteor's own settings). |
| `meteor-client/stashhunter_trips.json` | Saved trips for `.sh resume` (waypoints, progress, optional name). If it is ever unreadable, it is moved to `stashhunter_trips.json.corrupt` instead of being overwritten. |
| `meteor-client/StashHunter/NewChunks/<server>/<dimension>/*.txt` | Chunk data saved by NewerNewChunks, one file per chunk type (`NewChunkData.txt`, `OldChunkData.txt`, `BeingUpdatedChunkData.txt`, `OldGenerationChunkData.txt`, `BlockExploitChunkData.txt`) with one `[x, z]` chunk position per line. Older versions saved it under `StashHunter/NewChunks/` relative to the launcher's working directory; that folder is moved here automatically the first time it's needed. |
| `meteor-client/StashHunter/chest-index/<server>.json` | Containers recorded by `chest-index`: dimension, position (and the other half of a double chest), block, slot count, time, the items summed per id, and each shulker box inside with its name and contents. A file that can't be parsed is moved to `<server>.json.corrupt`. `.chest-index clear` deletes it. |
| `meteor-client/StashHunter/diagnostics/<server>.log` | One line per rejected candidate (time, dimension, position, reason, signals found), written by the scan. At 5 MB it moves to `<server>.log.old` and a new file starts. Use it to see why a suspected base wasn't reported. |
| `meteor-client/StashHunter/seeds.json` | The world seed per server (and where it came from), set by `.sh seed`, SeedCracker X or the migration of the old `world-seed`. Stored locally only and never sent anywhere. `.sh seed clear` removes the entry of the current server. A file that can't be parsed is moved to `seeds.json.corrupt`. |
| `meteor-client/StashHunter/reported-stashes/<server>.txt` | Stashes already reported on that server (`dimension x y z` per line), so they aren't reported again after a reconnect. `.clear-stashes` deletes it. |

All paths are relative to your Minecraft game directory. Config, trips and the chest index are written through a temp file (trips and the chest index on a background thread, so saving never stutters), so a crash mid-save keeps the previous version; leftover `*.tmp` files are cleaned up on the next start. Log output goes to the normal game log (`logs/latest.log`).

## Troubleshooting

- **"Please equip an Elytra before starting!"**: The flight only starts with an elytra in the chest slot.
- **The bot does not move after `.sh start`**: Make sure the `stash-hunter` module is enabled. The start command enables it, but disabling the module stops the flight.
- **No stashes are reported**:
  - Check `notification-density-threshold`. Finds below it only appear in chat.
  - A stash that is already reported, or has a stash waypoint nearby, is not reported again.
  - In `classic` sensitivity, `storage-only-mode` ignores everything that isn't a container, and nothing is reported as a hint.
  - Run `.sh diag` or read the diagnostics log: it names the reason a candidate was rejected (low score, structure, already reported). Try `sensitivity` `sensitive`.
  - Hints don't reach Discord unless `discord-hints` is on.
  - A warning that chunks "never loaded" means parts of the area were not scanned. Lower `scan-radius` (and the strip width) below the server's view distance, or fly slower.
- **Too many false positives**: Raise `block-detection-threshold` or `min-density-threshold`, or lower `max-volume-threshold`.
- **Too many hints**: Use `sensitivity` `normal` instead of `sensitive`, switch off the trace group that fires near you in the **Signals** settings (for example `entities` near a village; `.sh diag` shows the signals per category), or use `sensitivity` `classic` for no hints at all.
- **Seed filter off after a message**: `World seed placement does not match this server` means the seed's structures didn't show loot where expected. Check the seed (`.sh seed`), then `.sh seed <seed>` or `.sh seed clear`.
- **Too few hints**: Use `sensitivity` `sensitive` (hint score 4, stash score 15) and check that the trace groups in **Signals** are on. A single kind of trace (one portal, one concrete wall) is never a hint on purpose; `.sh diag` and the diagnostics log show candidates rejected for a low score.
- **Repairs never start**: The repair needs XP bottles in your inventory and a Mending elytra, and the module must be enabled (`.sh repair` shows its state).
- **The bot landed and stands still**: A low-rocket landing, a failed repair or a Baritone landing it couldn't take off from saves the flight and pauses it. Restock rockets / XP bottles and run `.sh resume`.
- **`.sh start` says a flight is already active**: Run `.sh stop` (or `.sh pause` to keep it as a trip) first.
- **No Discord messages**: Check the webhook URL. Rejected requests (for example a deleted webhook) are logged in `logs/latest.log`.

## Building from source

You need Git and a JDK. The mod is compiled with Java 25; Gradle itself also runs on JDK 21 and then downloads JDK 25 through its toolchain support if it isn't installed. Using JDK 25 for both is simplest.

```sh
git clone https://github.com/omtoi101/Stash-Hunter.git
cd Stash-Hunter
./gradlew build        # Windows: gradlew.bat build
```

- **Output:** the jar is written to `build/libs/`.
- **What `build` checks:** it also runs the unit tests and a whitespace check (Spotless). If the check fails, `./gradlew spotlessApply` fixes the formatting.

## Changelog

See [CHANGELOG.md](../CHANGELOG.md) for notable changes.

## License

Licensed under the **Apache License 2.0**. See [LICENSE](../LICENSE).

## Credits

- **omtoi**: original author and maintainer.
- **papxx**: port to Minecraft 26.2 and the current Meteor Client.
- **SeedCracker X** (19MisterX98, MIT): optional. If installed, Stash-Hunter receives the cracked world seed through its public API (`SeedCrackerAPI`); nothing of it is bundled or copied.
- **PathSeeker** (FaxHack / dev.journey, Apache-2.0): original `ActivatedSpawnerDetector` and `StackedMinecartsDetector`, ported and adapted.
