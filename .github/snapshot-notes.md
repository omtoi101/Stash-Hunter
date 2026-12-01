# Stash-Hunter for Minecraft 26.3 (snapshot)

This snapshot targets Minecraft 26.3 with Meteor Client 26.3. For Minecraft 26.2, stay on the 26.2.2 release.

> ⚠️ **Snapshot:** the storage looter has not been tested in game yet. Check its behaviour on a test world before relying on it.

## Highlights

- **Signal score detection.** Every find is rated by weight. Containers, shulker boxes and ender chests count alongside player traces such as signs, portals, placed bedrock, item frames and tunnels. Natural look-alikes are ignored.
- **Hints.** Small finds are reported as hints (chat, waypoint, Stash ESP outline, and Discord with `discord-hints`). A hint that grows into a stash reports "Stash Updated".
- **Seed structure locator.** With the world seed, containers inside vanilla structures are filtered out. Set it with `.sh seed <seed>`, or let SeedCracker X supply it.
- **Storage looter** (new, off by default). `.sh loot` breaks and picks up shulker boxes, takes the wanted items out of containers, packs loose loot into empty shulker boxes and stores them in your ender chest. Your own items stay untouched, and it pauses when other players come near.
- **Chest index window.** `.chest-index gui` (or the `gui-key` setting) opens a searchable window with *Go*, *Waypoint* and *Delete* buttons.
- **New modules, off by default:** `dropped-item-esp`, `mob-gear-esp` and `tunnel-esp`.

## Changed

- Requires Minecraft 26.3 and Meteor Client 26.3.
- `block-detection-threshold` now counts containers. `storage-only-mode` only applies in `classic`.
- Chest index loads on first use and saves every minute, also while the module is off.
- `slime-chunks` uses the seed from `.sh seed` and no longer has a `world-seed` setting.

## Fixed

- Obsidian walls no longer count as many portal frames.
- Moving entities no longer make a reported stash look grown.
- Mobs with player gear are no longer counted twice.
- Spawner tags are read safely on the 26.3 chunk packet.

## Links

- [Full changelog](https://github.com/omtoi101/Stash-Hunter/blob/port/26.3/CHANGELOG.md)
- [README: modules, settings and commands](https://github.com/omtoi101/Stash-Hunter/blob/port/26.3/README.md)
