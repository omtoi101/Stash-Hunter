# StorageLooter und Chest-Index-GUI Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ein neues Modul `storage-looter` räumt einen gefundenen Stash in Shulker-Kisten und die Endertruhe, und ein Fenster macht den Chest-Index durchsuchbar.

**Architecture:** Der Chest-Index wird vom Modul `chest-index` gelöst (`ChestIndexStore`, pro Server). Öffnen/Auslesen aus `ChestIndexer` wird in `OpenTracker` (rein, getestet) und `ContainerReader` (Minecraft) gezogen. Neues Paket `com.stashhunter.stashhunter.looter` mit reiner Logik (Item-Filter, Beute-Buchhaltung, Packen, Werkzeug, Platzwahl, Ziele, Entscheidung pro Tick) und einem Modul, das die Entscheidungen als mehrschrittige Aktionen ausführt. Die GUI liest denselben Index über eine getestete Abfrage-Klasse.

**Tech Stack:** Java 25, Minecraft 26.3 (Mojang-Namen), Meteor Client 26.3 (`WindowScreen`, `InvUtils`, `Friends`, `ItemListSetting`), Baritone optional, JUnit 5, Spotless.

**Spec:** `docs/superpowers/specs/2026-11-28-evaluation-looter-gui-design.md`

## Global Constraints

- Branch `port/26.3`, nach Port, Signal-Score und Struktur-Locator. Build: `./gradlew build` mit JDK 25 (`JAVA_HOME` auf `C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot`).
- Unit-Tests ohne Minecraft-Bootstrap: kein `Blocks.*`, `Items.*`, `ItemStack`, `Level`, keine Registries in getesteter Logik. Items in der reinen Logik als ID-String (`"minecraft:elytra"`).
- Clean-room: Klassenkopf von `StorageLooter` „Idee aus PathSeeker (StorageLooter), kein Code übernommen“ (Apache-2.0 erlaubt es, der Ablauf hier ist aber ein anderer).
- `storage-looter` Default aus, Kategorie Stash-Hunter. Setting-Namen und Chat-Texte englisch.
- Settings und Defaults: `loot-mode` (`whitelist`), `loot-list`, `ignore-list`, `loot-radius` (32, 4–128), `action-delay` (4 Ticks, 1–40), `use-baritone` (an), `pickup-ender-chest` (aus), `player-pause-radius` (64, 16–256), `notify-discord` (aus).
- Eigene Items sind tabu: gepackt und eingelagert wird nur, was in diesem Lauf dazukam. Rüstung (36–39) und Offhand (40) nie anfassen; Hotbar-Belegung nach jedem Setzen wiederherstellen. Eigene leere Shulker dürfen Packbehälter sein, eigene gefüllte nie.
- In die Endertruhe nur Shulker-Kisten, jede sofort nach dem Füllen bzw. Aufsammeln.
- Endertruhe nur mit Behutsamkeits-Spitzhacke abbauen, und nur mit `pickup-ender-chest`; sonst stehen lassen.
- Ohne Endertruhe (Inventar oder Block in Reichweite) kein Start: `"No ender chest - put one in your inventory or stand next to one."` Mit Fremdem im Radius kein Start: `"A player is nearby - not starting."`
- Pause (Fortschritt bleibt): Fremder (kein Meteor-Freund) im `player-pause-radius`; Schaden mit verursachender Entity. Abbruch (Lauf verworfen): Dimensionswechsel, Disconnect, Tod. Geleerte Container merkt sich die Sitzung (nicht auf Platte).
- Chest-Index: Einträge zeigen den Stand nach dem Looten; abgebaute Shulker-Blöcke werden entfernt; Index lädt beim ersten Zugriff pro Server und speichert alle 1200 Ticks und beim Verlassen, auch bei ausgeschaltetem Modul.
- `chest-index`-Auto-Open pausiert, solange der Looter läuft.

### Festlegungen dieses Plans (Spec überlässt sie dem Umsetzenden)

- **Zustandsautomat:** reine Entscheidung pro Tick (`LootDecision.next`) plus genau eine laufende mehrschrittige Aktion im Modul. Eine neue Entscheidung fällt nur, wenn keine Aktion läuft (Pause/Abbruch prüfen trotzdem jeden Tick).
- **Ohne Baritone:** Ziele außerhalb der Interaktionsreichweite werden nicht übersprungen, der Looter wartet (`"Walk closer to <x, y, z>"`, einmal pro Ziel). Stash-Shulker bricht er ohne Baritone nur, wenn sie höchstens 2 Blöcke waagerecht entfernt sind, damit der Drop aufgesammelt wird.
- **Drop aufsammeln:** nach dem Abbauen bis 60 Ticks auf ein `ItemEntity` mit Shulker-Kiste im Umkreis von 3 Blöcken warten; mit Baritone hinlaufen (`BaritoneBridge.startGetToBlock`); ist sie nach 200 Ticks nicht im Inventar: Pause `"Shulker box dropped at <x, y, z> - pick it up, then .sh loot"`.
- **Platzwahl:** nächster Block in Reichweite mit festem Boden darunter, Luft auf dem Platz und darüber (Shulker öffnet nach oben), keine Flüssigkeit, nicht im Spieler.
- **Leere Shulker:** zuerst erbeutete, dann eigene.
- **GUI-Zeilen:** eine Zeile je Container und Item (oben liegend) bzw. je Container, Shulker und Item (darin); höchstens 500 Zeilen.

### Vorbelegung der Listen (IDs ohne `minecraft:`)

- `loot-list`: `shulker_box` und die 16 Farb-Shulker, `netherite_ingot`, `netherite_scrap`, `netherite_block`, `netherite_helmet/chestplate/leggings/boots/sword/pickaxe/axe/shovel/hoe`, `diamond_block`, `diamond_helmet/chestplate/leggings/boots/sword/pickaxe/axe/shovel/hoe`, `elytra`, `totem_of_undying`, `enchanted_golden_apple`, `golden_apple`, `enchanted_book`, `end_crystal`, `beacon`, `nether_star`.
- `ignore-list`: `dirt`, `stone`, `cobblestone`, `cobbled_deepslate`, `deepslate`, `granite`, `diorite`, `andesite`, `tuff`, `netherrack`, `gravel`, `sand`, `rotten_flesh`, `bone`, `string`, `spider_eye`, `poisonous_potato`, `wheat_seeds`.

## Review Focus

- **Doppelkiste:** beide Hälften sind ein Container; nach dem Leeren der einen darf die andere nicht noch einmal geöffnet werden. Test in Task 4 (`otherHalfOfDoubleChestIsSkipped`).
- **Eigene Stapel gleicher Art:** erbeutete Goldäpfel landen auf dem eigenen Stapel; gepackt werden nur die dazugekommenen. Test in Task 3 (`lootMergedIntoOwnStackCountsOnlyTheExtra`).
- **Spieler isst/verbraucht eigene Items während des Laufs:** der eigene Anteil sinkt mit, verbrauchte eigene Items werden nicht als Beute „frei“. Test in Task 3 (`consumedOwnItemsLowerTheOwnShare`).
- **Shulker in Shulker:** Vanilla verbietet es; der Packer legt erbeutete Shulker nie in einen Packbehälter, sondern direkt in die Endertruhe. Test in Task 3 (`shulkersAreNeverPackedIntoShulkers`).
- **Endertruhe voll mitten im Einlagern:** Stopp mit Grund, die nicht eingelagerten Shulker bleiben im Inventar, nichts wird weggeworfen. Test in Task 5 (`fullEnderChestStopsAndKeepsTheRest`).

---

### Task 1: Chest-Index unabhängig vom Modul

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/utils/ChestIndexStore.java`
- Modify: `src/main/java/com/stashhunter/stashhunter/utils/ChestIndex.java` (öffentliches `delete`)
- Modify: `src/main/java/com/stashhunter/stashhunter/modules/ChestIndexer.java` (`index()`, `onGameLeft`, Save-Takt)
- Modify: `src/main/java/com/stashhunter/stashhunter/commands/ChestIndexCommand.java` (`index()`)
- Modify: `src/main/java/com/stashhunter/stashhunter/StashHunter.java` (`ChestIndexStore.init()`)
- Test: `src/test/java/com/stashhunter/stashhunter/utils/ChestIndexTest.java`

**Interfaces:**
- Produces:
  - `ChestIndex.delete(String dimension, Pos pos)` — entfernt den Container (bei Doppelkiste beide Hälften), setzt `dirty`.
  - `ChestIndexStore` (statisch, Client-Thread): `static void init()` (auf `MeteorClient.EVENT_BUS`: `TickEvent.Post` speichert alle 1200 Ticks `saveIfDirty`, `GameLeftEvent` ruft `close()` und vergisst den Index), `static ChestIndex current()` (`null` außerhalb einer Welt; lädt `StashHunter/chest-index/<ServerKey>.json` beim ersten Zugriff).
  - `ChestIndexer.index()` gibt `ChestIndexStore.current()` zurück; Laden, Speichern und `close` liegen nicht mehr im Modul.

- [ ] **Step 1: Failing tests**

```java
@Test void deleteRemovesBothHalvesAndSaves()  // Doppelkiste put, delete(dim, pair) → contains(pos) false, contains(pair) false, nach saveIfDirty + neu laden weiter weg
@Test void deleteOfUnknownPosChangesNothing() // delete auf leere Position → kein Save (Datei bleibt unverändert)
```
- [ ] **Step 2: Fehlschlag sehen** — Run: `./gradlew test --tests '*ChestIndexTest'` — Expected: FAIL (Methode fehlt)
- [ ] **Step 3: `delete` implementieren, `ChestIndexStore` anlegen, Modul und Befehl umstellen**
- [ ] **Step 4: Build** — Run: `./gradlew build` — Expected: `BUILD SUCCESSFUL`, alle Tests grün
- [ ] **Step 5: Commit** — `git commit -m "Load and save the chest index per server, independent of the module"`

### Task 2: Gemeinsamer Öffner

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/utils/OpenTracker.java`
- Create: `src/main/java/com/stashhunter/stashhunter/utils/ContainerReader.java`
- Modify: `src/main/java/com/stashhunter/stashhunter/modules/ChestIndexer.java` (`onInteractBlock`, `onTick`, `record`, `toStack`, `otherHalf`, `isStorageMenu`, `isIndexable`, `click`)
- Test: `src/test/java/com/stashhunter/stashhunter/utils/OpenTrackerTest.java`

**Interfaces:**
- Consumes: Task 1.
- Produces:
  - `final class OpenTracker<M>`: `OpenTracker(int timeoutTicks)`, `void clicked(BlockPos pos, boolean auto, int tick)`, `boolean pending()`, `record Opened<M>(M menu, BlockPos pos, boolean auto)`, `Opened<M> poll(int tick, M openMenu, boolean storageMenu, int stateId)` — liefert das Menü einmal, sobald nach einem Klick ein Storage-Menü mit `stateId != 0` offen ist; nach `timeoutTicks` ohne Menü verfällt der Klick.
  - `final class ContainerReader`: `static final Set<Block> INDEXABLE`, `static boolean isIndexable(BlockState state)`, `static boolean isStorageMenu(AbstractContainerMenu menu)`, `static ChestIndex.Entry read(AbstractContainerMenu menu, BlockPos pos, BlockState state, String dimension)`, `static BlockPos otherHalf(BlockPos pos, BlockState state, int slots)`, `static void click(BlockPos target, boolean lookAt)`.
  - `ChestIndexer` nutzt beide; sein Verhalten bleibt gleich (Timeout 40 Ticks, Neu-Lesen alle 10 Ticks, Auto-Open schließt, eigene Klicks bleiben offen). Die Pause während des Lootens kommt in Task 6 dazu.

- [ ] **Step 1: Failing tests** (Menüs als Strings)

```java
@Test void menuIsTakenOnlyAfterContents()     // clicked(p, true, 0); poll(1, "m", true, 0) == null; poll(2, "m", true, 3) == Opened("m", p, true)
@Test void clickExpiresAfterTimeout()         // clicked(p, true, 0); poll(41, null, false, 0) == null; pending() == false
@Test void nonStorageMenuIsIgnored()          // poll(1, "furnace", false, 5) == null, pending() bleibt true
@Test void openedIsReportedOnce()             // nach Opened liefert der nächste poll null
@Test void playerClickIsNotAuto()             // clicked(p, false, 0) → Opened.auto == false
```
- [ ] **Step 2: Fehlschlag sehen** — Run: `./gradlew test --tests '*OpenTrackerTest'` — Expected: FAIL
- [ ] **Step 3: `OpenTracker` implementieren** — gleicher Befehl → PASS
- [ ] **Step 4: `ContainerReader` herauslösen, `ChestIndexer` umstellen** (Logik verschieben, nicht ändern)
- [ ] **Step 5: Build** — Run: `./gradlew build` — Expected: `BUILD SUCCESSFUL`, `ChestIndexTest` unverändert grün
- [ ] **Step 6: Commit** — `git commit -m "Extract container opening and reading from chest-index"`

### Task 3: Beute-Logik: Filter, Buchhaltung, Packen, Werkzeug, Zusammenfassung

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/looter/LootMode.java`
- Create: `src/main/java/com/stashhunter/stashhunter/looter/LootFilter.java`
- Create: `src/main/java/com/stashhunter/stashhunter/looter/InvItem.java`
- Create: `src/main/java/com/stashhunter/stashhunter/looter/LootLedger.java`
- Create: `src/main/java/com/stashhunter/stashhunter/looter/PackPlanner.java`
- Create: `src/main/java/com/stashhunter/stashhunter/looter/ToolChoice.java`
- Create: `src/main/java/com/stashhunter/stashhunter/looter/LootSummary.java`
- Test: `src/test/java/com/stashhunter/stashhunter/looter/LootFilterTest.java`, `LootLedgerTest.java`, `PackPlannerTest.java`, `ToolChoiceTest.java`, `LootSummaryTest.java`

**Interfaces:**
- Produces:
  - `enum LootMode { WHITELIST, BLACKLIST }`
  - `LootFilter`: `static final List<String> DEFAULT_LOOT_LIST`, `static final List<String> DEFAULT_IGNORE_LIST` (Vorbelegung oben, mit `minecraft:`), `static boolean wanted(String itemId, LootMode mode, Set<String> lootList, Set<String> ignoreList)`, `static boolean isShulkerBox(String itemId)` (`shulker_box` und `*_shulker_box`).
  - `record InvItem(int slot, String id, String key, int count, boolean shulker, boolean emptyShulker)` — `key` = ID plus Komponenten-Hash (verzauberte/benannte/gefüllte Stapel unterscheiden sich); nur Slots 0–35.
  - `LootLedger`: `LootLedger(List<InvItem> atStart)`, `int looted(InvItem now)` — Anteil des Stapels, der in diesem Lauf dazukam: gleicher `key` wie beim Start → `count - own` (mindestens 0), anderer Inhalt oder beim Start leer → ganzer Stapel. Sinkt `count` unter den eigenen Anteil, sinkt der eigene Anteil dauerhaft mit.
  - `PackPlanner`: `static OptionalInt packingShulker(List<InvItem> inventory, LootLedger ledger)` (leere Shulker, erbeutete zuerst, dann eigene), `static List<Integer> slotsToPack(List<InvItem> inventory, LootLedger ledger)` (Slots mit erbeutetem Anteil, keine Shulker), `static List<Integer> shulkersToStore(List<InvItem> inventory, LootLedger ledger)` (erbeutete Shulker, die nicht leer sind), `static boolean inventoryFull(List<InvItem> inventory)` (kein freier Slot 0–35).
  - `record HotbarItem(int slot, String id, boolean silkTouch)`; `ToolChoice`: `static OptionalInt forShulker(List<HotbarItem> hotbar)` (Spitzhacke, sonst leer = aktuelle Hand), `static OptionalInt forEnderChest(List<HotbarItem> hotbar)` (nur Spitzhacke mit Behutsamkeit).
  - `LootSummary`: `void containerEmptied()`, `void shulkerStored()`, `void taken(String itemId, int count)`, `void leftInInventory(int stacks)`, `List<String> lines()` — `"Looted <n> containers, stored <k> shulker boxes."`, `"Most items: <count>x <id>, …"` (bis zu 5, ohne `minecraft:`), und `"<s> looted stacks are still in your inventory."` nur wenn `s > 0`.

- [ ] **Step 1: Failing tests**

```java
// LootFilterTest
@Test void whitelistTakesOnlyListedItems()        // elytra ja, dirt nein
@Test void blacklistTakesAllButIgnored()          // dirt nein, cobweb ja
@Test void defaultLootListHasAllSeventeenShulkers()
@Test void everyColoredShulkerIsAShulkerBox()     // "minecraft:lime_shulker_box" true, "minecraft:shulker_shell" false
// LootLedgerTest
@Test void emptySlotFilledIsAllLoot()
@Test void lootMergedIntoOwnStackCountsOnlyTheExtra() // own 10 golden_apple, jetzt 15 → 5
@Test void consumedOwnItemsLowerTheOwnShare()     // own 10, jetzt 7 → 0; danach 12 → 5
@Test void differentKeyInSlotIsAllLoot()          // Start: dirt, jetzt (gleicher Slot) elytra → 1
// PackPlannerTest
@Test void lootedEmptyShulkerIsUsedBeforeOwn()
@Test void ownFilledShulkerIsNeverUsedOrStored()
@Test void shulkersAreNeverPackedIntoShulkers()   // erbeuteter gefüllter Shulker nicht in slotsToPack, aber in shulkersToStore
@Test void onlyLootedSlotsArePacked()             // eigene Hotbar-Spitzhacke nie dabei
@Test void fullMeansNoFreeMainOrHotbarSlot()
// ToolChoiceTest
@Test void pickaxePreferredForShulker()
@Test void noPickaxeUsesTheHand()                 // forShulker(empty hotbar) empty
@Test void enderChestNeedsSilkTouchPickaxe()      // nur silkTouch=false → empty; diamond_pickaxe silkTouch → Slot
// LootSummaryTest
@Test void summaryNamesTopFiveItems()
@Test void leftoverLineOnlyWhenSomethingIsLeft()
```
- [ ] **Step 2: Fehlschlag sehen** — Run: `./gradlew test --tests 'com.stashhunter.stashhunter.looter.*'` — Expected: FAIL
- [ ] **Step 3: Implementieren**
- [ ] **Step 4: Grün** — gleicher Befehl — Expected: PASS
- [ ] **Step 5: Commit** — `git commit -m "Add loot filter, loot ledger, packing and tool choice"`

### Task 4: Ziele, Platzwahl, Kampfschaden

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/looter/LootTarget.java`
- Create: `src/main/java/com/stashhunter/stashhunter/looter/TargetOrder.java`
- Create: `src/main/java/com/stashhunter/stashhunter/looter/PlaceSpot.java`
- Create: `src/main/java/com/stashhunter/stashhunter/looter/CombatDamage.java`
- Test: `src/test/java/com/stashhunter/stashhunter/looter/TargetOrderTest.java`, `PlaceSpotTest.java`, `CombatDamageTest.java`

**Interfaces:**
- Produces:
  - `record LootTarget(BlockPos pos, BlockPos pair, boolean shulker)` (`pair` = andere Hälfte einer Doppelkiste oder `null`)
  - `TargetOrder`: `static List<LootTarget> order(BlockPos player, Collection<LootTarget> targets, Set<BlockPos> handled)` — ohne `handled` (Position oder `pair`), Shulker zuerst, dann nach Entfernung zum Spieler; gleiche Doppelkiste nur einmal.
  - `PlaceSpot`: `interface Grid { boolean solid(int x, int y, int z); boolean air(int x, int y, int z); boolean liquid(int x, int y, int z); }`, `static Optional<BlockPos> find(Grid grid, BlockPos feet, int reach, Set<BlockPos> blocked)` — Regeln aus „Platzwahl“; `blocked` = Spieler-Blöcke (Füße, Kopf).
  - `CombatDamage`: `static boolean pauses(String damageTypeId, boolean hasCausingEntity)` — `true` nur mit verursachender Entity; `minecraft:fall`, `starve`, `drown`, `in_wall`, `on_fire`, `in_fire`, `lava`, `cactus`, `freeze` nie.

- [ ] **Step 1: Failing tests**

```java
@Test void shulkersComeFirstThenByDistance()
@Test void handledTargetsAreSkipped()
@Test void otherHalfOfDoubleChestIsSkipped()     // handled enthält pos, Target mit pair == pos → weg
@Test void spotNeedsFloorAndHeadroom()           // Luft über festem Boden, darüber Block → kein Platz dort
@Test void spotNeverInLiquidOrPlayer()
@Test void nearestSpotWins()
@Test void noSpotInReachIsEmpty()
@Test void fallDamageDoesNotPause()              // pauses("minecraft:fall", false) false
@Test void playerAttackPauses()                  // pauses("minecraft:player_attack", true) true
@Test void lavaNeverPausesEvenWithEntity()       // pauses("minecraft:lava", true) false
```
- [ ] **Step 2: Fehlschlag sehen** — Run: `./gradlew test --tests '*TargetOrderTest' --tests '*PlaceSpotTest' --tests '*CombatDamageTest'` — Expected: FAIL
- [ ] **Step 3: Implementieren**
- [ ] **Step 4: Grün** — gleicher Befehl — Expected: PASS
- [ ] **Step 5: Commit** — `git commit -m "Add loot target order, placement spots and combat damage rule"`

### Task 5: Entscheidung pro Tick

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/looter/LootObservation.java`
- Create: `src/main/java/com/stashhunter/stashhunter/looter/LootDecision.java`
- Test: `src/test/java/com/stashhunter/stashhunter/looter/LootDecisionTest.java`

**Interfaces:**
- Consumes: Task 4 (`LootTarget`).
- Produces:
  - `record LootObservation(boolean dead, boolean dimensionChanged, boolean disconnected, boolean strangerNear, boolean combatDamage, boolean shulkerToStore, boolean enderChestUsable, boolean enderChestFull, boolean inventoryFull, boolean packingShulker, boolean lootedLooseItems, List<LootTarget> targets, boolean nextInReach, boolean baritone)` — `targets` schon geordnet (Task 4).
  - `enum LootAction { ABORT, PAUSE, STOP, STORE, PACK, BREAK_SHULKER, LOOT_CONTAINER, WALK, WAIT, FINISH }`
  - `record Decision(LootAction action, LootTarget target, String reason)`
  - `static Decision LootDecision.next(LootObservation o)` — Reihenfolge, erste passende Regel gewinnt:
    1. `dead` → ABORT „You died“; `dimensionChanged` → ABORT „Dimension changed“; `disconnected` → ABORT „Disconnected“.
    2. `strangerNear` → PAUSE „A player is nearby“; `combatDamage` → PAUSE „You took damage“.
    3. `shulkerToStore`: `enderChestFull` → STOP „Ender chest full“; `enderChestUsable` → STORE; sonst STOP „No ender chest“.
    4. `inventoryFull`: `packingShulker` → PACK; sonst STOP „No empty shulker box left“.
    5. Erstes Ziel: nicht `nextInReach` → `baritone` ? WALK : WAIT „Walk closer to <x, y, z>“; sonst Shulker → BREAK_SHULKER, sonst LOOT_CONTAINER.
    6. Keine Ziele: `lootedLooseItems && packingShulker` → PACK; sonst FINISH.

- [ ] **Step 1: Failing tests** (Builder-Hilfe `obs()` mit allen Feldern `false`/leer)

```java
@Test void deathAbortsBeforeEverything()
@Test void strangerPausesEvenWithWorkLeft()
@Test void storedRightAfterPickingUpAShulker()        // shulkerToStore + usable → STORE, auch wenn Ziele übrig
@Test void fullEnderChestStopsAndKeepsTheRest()       // shulkerToStore + enderChestFull → STOP "Ender chest full"
@Test void fullInventoryPacksWhenAShulkerIsFree()
@Test void fullInventoryWithoutShulkerStops()
@Test void shulkerTargetIsBrokenNotOpened()
@Test void farTargetWalksWithBaritoneAndWaitsWithout()
@Test void leftoversArePackedAtTheEnd()               // keine Ziele, lose Beute, Packbehälter → PACK
@Test void finishWhenNothingIsLeft()
```
- [ ] **Step 2: Fehlschlag sehen** — Run: `./gradlew test --tests '*LootDecisionTest'` — Expected: FAIL
- [ ] **Step 3: Implementieren**
- [ ] **Step 4: Grün** — gleicher Befehl — Expected: PASS
- [ ] **Step 5: Commit** — `git commit -m "Decide the storage looter's next step from one observation"`

### Task 6: Modul `storage-looter` und `.sh loot`

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/modules/StorageLooter.java`
- Create: `src/main/java/com/stashhunter/stashhunter/looter/LootActions.java`
- Modify: `src/main/java/com/stashhunter/stashhunter/modules/ChestIndexer.java` (`canAutoOpen` prüft `StorageLooter.isRunning()`)
- Modify: `src/main/java/com/stashhunter/stashhunter/modules/StashHunterModule.java` (`nearestFoundStash`)
- Modify: `src/main/java/com/stashhunter/stashhunter/commands/StashHunterCommand.java` (`loot`, Hilfe-Text)
- Modify: `src/main/java/com/stashhunter/stashhunter/StashHunter.java` (Modul registrieren)

**Interfaces:**
- Consumes: Tasks 1–5, `BaritoneBridge`, `DiscordWebhook.sendMessage`.
- Produces:
  - `StorageLooter`: `static boolean isRunning()`, `void startOrResume()` (vom Befehl und von `onActivate`), Settings aus den Global Constraints (`loot-list`/`ignore-list` als `ItemListSetting`, Defaults aus `LootFilter`-IDs über `BuiltInRegistries.ITEM`, unbekannte IDs übersprungen).
  - `StashHunterModule.nearestFoundStash(Dimension dim, BlockPos pos, int maxDistance)` → `Optional<Set<BlockPos>>` (Positionen des nächsten `FoundStash` dieser Sitzung, dessen Mitte höchstens `maxDistance` entfernt ist).
  - `LootActions` (Client-Thread, eine Aktion zur Zeit): `boolean busy()`, `void tick()`, `void cancel()`, und je eine Startmethode für `WALK`, `BREAK_SHULKER`, `LOOT_CONTAINER`, `PACK`, `STORE`; jeder Inventar-Klick und jedes Öffnen/Setzen/Abbauen mit mindestens `action-delay` Ticks Abstand.

Ablauf im Modul:
- Start: Fremder im Radius → Meldung, aus. Keine Endertruhe → Meldung, aus. Bereich = Container-Positionen aus `nearestFoundStash(dim, player, loot-radius)`, sonst alle `ContainerReader.INDEXABLE`-Blöcke im Umkreis `loot-radius`; Endertruhen-Blöcke sind nie Ziel, aber nutzbare Endertruhe. `LootLedger` aus dem Inventar beim ersten Start; bei Fortsetzen nach Pause bleibt er.
- Jeden Tick: `LootObservation` bauen, Pause/Abbruch sofort; sonst, wenn `LootActions` frei ist, `LootDecision.next` ausführen.
- `LOOT_CONTAINER`: öffnen (`ContainerReader.click` + `OpenTracker`), gewollte Items per Quick-Move ins Inventar, bei vollem Inventar abbrechen (Container bleibt unerledigt), schließen, `ContainerReader.read` → `ChestIndexStore.current().put`, Container und `pair` als erledigt merken.
- `BREAK_SHULKER`: Werkzeug aus `ToolChoice.forShulker`, abbauen, Drop wie unter „Drop aufsammeln“, `ChestIndexStore.current().delete`.
- `PACK`: Shulker aus `PackPlanner.packingShulker` an `PlaceSpot.find` setzen, öffnen, `slotsToPack` hineinschieben, schließen, abbauen, aufsammeln; Hotbar zurücktauschen.
- `STORE`: Endertruhe in Reichweite nutzen, sonst aus dem Inventar setzen; `shulkersToStore` hineinschieben; voll → `enderChestFull` merken. Selbst gesetzte Endertruhe nur mit `pickup-ender-chest` und `ToolChoice.forEnderChest` abbauen.
- `PAUSE`/`STOP`/`ABORT`/`FINISH`: Chat mit Grund; mit `notify-discord` dieselbe Zeile mit den Koordinaten des Bereichs an Discord; `FINISH` und `STOP` zusätzlich `LootSummary.lines()`; Modul aus. Pause behält Ledger, Ziele und erledigte Container; Abbruch verwirft Ledger und Aktion, erledigte Container bleiben für die Sitzung (Disconnect leert sie).
- `.sh loot`: `startOrResume()`; schaltet das Modul ein, falls aus.

Kein Unit-Test möglich (Minecraft-Bootstrap). Prüfung über Compile, Spotless und die In-game-Checkliste (Task 8).

- [ ] **Step 1: `nearestFoundStash` und Registrierung**
- [ ] **Step 2: `LootActions`**
- [ ] **Step 3: `StorageLooter` mit Settings, Start, Beobachtung und Ausführung**
- [ ] **Step 4: `.sh loot` und Auto-Open-Pause in `chest-index`**
- [ ] **Step 5: Build** — Run: `./gradlew build` — Expected: `BUILD SUCCESSFUL`, alle Tests grün
- [ ] **Step 6: Commit** — `git commit -m "Add the storage-looter module and .sh loot"`

### Task 7: Chest-Index-GUI

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/utils/ChestIndexQuery.java`
- Create: `src/main/java/com/stashhunter/stashhunter/utils/ChestIndexActions.java`
- Create: `src/main/java/com/stashhunter/stashhunter/gui/ChestIndexScreen.java`
- Modify: `src/main/java/com/stashhunter/stashhunter/commands/ChestIndexCommand.java` (`gui`; Hinlaufen/Waypoint über `ChestIndexActions`)
- Modify: `src/main/java/com/stashhunter/stashhunter/modules/ChestIndexer.java` (Setting `gui-key`)
- Test: `src/test/java/com/stashhunter/stashhunter/utils/ChestIndexQueryTest.java`

**Interfaces:**
- Consumes: Task 1.
- Produces:
  - `ChestIndexQuery`: `enum Sort { COUNT, DISTANCE, ITEM }`, `record Row(ChestIndex.Entry entry, String item, int count, String shulkerName, boolean inShulker, double distance)`, `static List<Row> rows(Collection<ChestIndex.Entry> entries, String query, boolean shulkersOnly, String dimension, ChestIndex.Pos player, Sort sort, int limit)` — `query` passt auf Item-ID (Teilstring, mit oder ohne `minecraft:`) oder Shulker-Namen, ohne Groß/Klein; leer = alles; `dimension` `null` = alle; `distance` nur in der Spieler-Dimension, sonst `Double.NaN` (sortiert ans Ende); COUNT absteigend, DISTANCE/ITEM aufsteigend.
  - `ChestIndexActions` (aus `ChestIndexCommand` gezogen): `static void walkTo(ChestIndex.Entry entry, String server)` (Baritone, sonst Koordinaten in die Zwischenablage), `static void addWaypoint(ChestIndex.Entry entry, String label, String server)`.
  - `ChestIndexScreen extends WindowScreen` (Titel „Chest Index“): Suchfeld, Checkboxen „Shulkers only“, „This dimension only“, Sortierwahl, Tabelle Item | Count | Container (Block bzw. „shulker box "<name>"“) | Coordinates | Distance | Knöpfe *Go*, *Waypoint*, *Delete* (`ChestIndexStore.current().delete`, Liste neu aufbauen). Neu aufbauen bei jeder Eingabe; Limit 500.
  - `.chest-index gui` öffnet das Fenster über Meteors `Utils.screenToOpen`; `gui-key` (`KeybindSetting`, Default ungesetzt) in `chest-index` öffnet es auch bei ausgeschaltetem Modul.

- [ ] **Step 1: Failing tests**

```java
@Test void emptyQueryListsEveryItemRow()
@Test void queryMatchesIdWithOrWithoutNamespace()   // "diamond" und "minecraft:diamond" finden diamond_block
@Test void queryMatchesShulkerName()                // "kit" findet Zeilen aus Shulker "PvP Kit"
@Test void shulkersOnlyKeepsRowsInsideShulkers()
@Test void otherDimensionHasNoDistanceAndSortsLast()
@Test void defaultSortIsCountDescending()
@Test void limitCapsTheRows()
```
- [ ] **Step 2: Fehlschlag sehen** — Run: `./gradlew test --tests '*ChestIndexQueryTest'` — Expected: FAIL
- [ ] **Step 3: `ChestIndexQuery` implementieren** — gleicher Befehl → PASS
- [ ] **Step 4: `ChestIndexActions` herausziehen, Fenster, Befehl und Keybind**
- [ ] **Step 5: Build** — Run: `./gradlew build` — Expected: `BUILD SUCCESSFUL`
- [ ] **Step 6: Commit** — `git commit -m "Add a chest index window"`

### Task 8: Doku und In-game-Checkliste

**Files:**
- Modify: `README.md` (*Modules and settings* → `storage-looter`, `chest-index` `gui-key`; *Commands* → `.sh loot`, `.chest-index gui`)
- Modify: `CHANGELOG.md` (`[Unreleased]`: *Added* StorageLooter, Chest-Index-Fenster; *Changed* Chest-Index lädt/speichert auch bei ausgeschaltetem Modul)
- Modify: `PLAN.md` (Abschnitt 1: Checkliste „StorageLooter und Chest-Index-Fenster“; Abschnitt 3: 63, 73 nach Erledigt, 74 entfällt mit Hinweis auf `better-tooltips`)

- [ ] **Step 1: README und CHANGELOG** nach den tatsächlichen Namen.
- [ ] **Step 2: PLAN.md-Checkliste:** Singleplayer-Stash (3 Shulker, 6 Kisten mit Netherite/Diamant/Erde, eigene Endertruhe im Inventar): mit Baritone werden Shulker abgebaut und eingelagert, Kisten geleert, Erde bleibt (whitelist), Zusammenfassung stimmt; `blacklist` nimmt alles außer der `ignore-list`; ohne Baritone wartet der Looter mit „Walk closer …“ und arbeitet weiter, sobald man hingeht; eigene Hotbar, Rüstung, eigene gefüllte Shulker bleiben unberührt, eigene Goldäpfel werden nicht eingelagert; volles Inventar → leerer Shulker wird gesetzt, gefüllt, abgebaut, eingelagert; keine leere Shulker mehr → Stopp mit Grund; Endertruhe voll → Stopp, Shulker bleiben im Inventar; ohne Endertruhe kein Start; selbst gesetzte Endertruhe bleibt stehen, mit `pickup-ender-chest` und Behutsamkeit wird sie aufgehoben, ohne Behutsamkeit nicht; zweiter Account kommt in 64 Blöcke → Pause, `.sh loot` setzt fort und überspringt geleerte Kisten; Treffer durch Mob → Pause, Fallschaden nicht; Tod/Dimensionswechsel → Abbruch; Doppelkiste nur einmal; `chest-index` zeigt danach den Rest, abgebaute Shulker sind weg; Auto-Open öffnet während des Laufs nichts; Anti-Cheat-Server mit Default-`action-delay` kein Kick; `.chest-index gui`: Suche, Filter, Sortierung, *Go* (mit/ohne Baritone), *Waypoint*, *Delete*; `gui-key` bei ausgeschaltetem Modul.
- [ ] **Step 3: Prüfen** — Run: `git grep -n "storage-looter\|\.sh loot\|chest-index gui" README.md` — Expected: Treffer in Modul- und Command-Tabelle.
- [ ] **Step 4: Commit** — `git commit -m "Document the storage looter and the chest index window"`
