# Struktur-Locator Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Mit bekanntem Welt-Seed fallen Container, die sicher zu einer großen Vanilla-Struktur gehören, aus dem Signal-Score; die Volumen-/Dichte-Schätzung wird dafür lockerer.

**Architecture:** Neues Paket `com.stashhunter.stashhunter.structures` mit reiner, ohne Minecraft-Bootstrap testbarer Logik: Worldgen-Daten aus dem Jar lesen, Vanilla-Platzierung nachrechnen, Start-Chunks per Biom bestätigen, Treffer abfragen, Selbstprüfung, Seed-Speicher pro Server. Eine dünne Minecraft-Schicht (`SeedService`) liefert Seed und Biome; `SignalClusterer` fragt über `ContainerFilter` vor allen anderen Strukturprüfungen den Locator.

**Tech Stack:** Java 25, Minecraft 26.3 (Mojang-Namen), Meteor Client 26.3, Gson (aus Minecraft), JUnit 5, Spotless; optional SeedCracker X (nur `compileOnly`).

**Spec:** `docs/superpowers/specs/2026-11-28-structure-locator-design.md`

## Global Constraints

- Branch `port/26.3`, auf Port und Signal-Score aufsetzend. Build: `./gradlew build` mit JDK 25 (`JAVA_HOME` auf `C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot`).
- Unit-Tests ohne Minecraft-Bootstrap: kein `Blocks.*`, `Items.*`, `Level`, keine Registries in getesteter Logik. Erlaubt: `BlockPos`, `ChunkPos.pack/getX/getZ`, Meteors `Dimension`, Gson, Ressourcen aus dem Minecraft-Jar über den Classloader.
- Der Seed verlässt den Rechner nie: keine Übertragung, nicht in Discord, nicht im Log, nicht im Diagnose-Log. Im Chat nur mit `.sh seed show`.
- Neue Settings in `stash-hunter`: `use-seed-structures` (Default an), `relax-with-seed` (Default an). Setting-Namen und Chat-Texte englisch.
- Ablehnungsgrund „structure (seed)“ (`Rejection.STRUCTURE_SEED`, existiert schon) mit Strukturtyp.
- Nur die CONTAINER-Kategorie wird gefiltert; STRONG (Shulker, Endertruhe) und Spuren nie.
- Nur `normal`/`sensitive`. `classic` bleibt exakt 26.2.2 (kein Seed-Filter, keine Lockerung).
- Unbestätigte Kandidaten (Start-Chunk nie gesehen) filtern nie.
- Kein Filter in Start-Chunks, die `NewerNewChunks` (aktiv) als „old generation“ kennt.
- Selbstprüfung: ab 10 beurteilten Kandidaten und Trefferquote unter 30 % schaltet sich der Locator für diesen Server ab, Chat: `"World seed placement does not match this server - seed structure filter turned off."`
- Seed-Reihenfolge: manual > SeedCracker X > Singleplayer. Speicher `meteor-client/StashHunter/seeds.json`, über `AtomicFiles`.
- SeedCracker X: Entrypoint `seedcrackerx`, Interface `kaptainwutax.seedcrackerX.api.SeedCrackerAPI#pushWorldSeed(long)`, `compileOnly` über Modrinth-Maven, `suggests` in `fabric.mod.json`, Übergabe per `mc.execute`, Chat `"World seed received from SeedCracker X"`.
- Ohne Seed meldet `slime-chunks` `"No world seed - use .sh seed <seed>"`.
- Task 2, Step 1 braucht den Nutzer (Testdaten in-game). Die anderen Tasks hängen davon nicht ab; mit Task 3 weitermachen, solange die Daten fehlen.

### Festlegungen dieses Plans (Spec überlässt sie dem Umsetzenden)

- **Keine Fallback-Tabelle.** Ein Test sichert, dass alle Sets im 26.3-Jar liegen. Fehlen sie zur Laufzeit, bleibt der Locator aus (Warnung im Log).
- **Mineshafts filtern keine Container.** Ihre Beute liegt in Kisten-Loren (Entities, `CHEST_MINECART` = WEAK_TRACE), es gibt keinen Container zu filtern. Mit Radius 112 läge fast die Hälfte des Untergrunds in irgendeinem Mineshaft-Radius (Anti-Ziel 1). Mineshafts werden berechnet, getestet und zählen für die Selbstprüfung.
- **„Seit Version“ entfällt.** Die einzige Altersinformation ist „old generation“ (vor 1.18), und dort wird ohnehin gar nicht gefiltert.
- **Lockerung:** `maxVolume × 4`, `minDensity ÷ 4` (Konstanten in `ClassicRule`).
- **Biom-Stelle:** Mitte des Start-Chunks (Block x+8, z+8) auf der Proben-Höhe der Tabelle; `surface` = Heightmap `MOTION_BLOCKING` des Client-Chunks an dieser Stelle.
- **Selbstprüfung:** beurteilt wird ein bestätigter Start, sobald alle 5×5 Chunks um ihn gescannt sind. Beleg = im 5×5-Bereich und Höhenbereich mindestens ein CONTAINER-Signal, ein Spawner oder ein `CHEST_MINECART`. Typen ohne verlässliche Beute (Dorf, Iglu, Ozeanruine, Stronghold) werden nicht beurteilt.

| `StructureKind` | Structure-IDs (`minecraft:`) | Dimension | Radius | Höhenbereich | Biom-Probe | Filtert | Selbstprüfung |
|---|---|---|---|---|---|---|---|
| `VILLAGE` | `village_plains/desert/savanna/snowy/taiga` | Overworld | 96 | surface −24 … +40 | surface | ja | nein |
| `MINESHAFT` | `mineshaft`, `mineshaft_mesa` | Overworld | 112 | −64 … 100 | surface | **nein** | ja |
| `ANCIENT_CITY` | `ancient_city` | Overworld | 96 | −64 … 0 | y −27 | ja | ja |
| `TRIAL_CHAMBER` | `trial_chambers` | Overworld | 64 | −64 … 10 | y −30 | ja | ja |
| `STRONGHOLD` | `stronghold` | Overworld | 176 | −64 … 70 | – (immer bestätigt) | ja | nein |
| `MANSION` | `mansion` | Overworld | 96 | surface −8 … +40 | surface | ja | ja |
| `OUTPOST` | `pillager_outpost` | Overworld | 32 | surface −8 … +32 | surface | ja | ja |
| `DESERT_PYRAMID` | `desert_pyramid` | Overworld | 16 | surface −20 … +15 | surface | ja | ja |
| `JUNGLE_TEMPLE` | `jungle_pyramid` | Overworld | 16 | surface −8 … +15 | surface | ja | ja |
| `SHIPWRECK` | `shipwreck`, `shipwreck_beached` | Overworld | 24 | 20 … 100 | surface | ja | ja |
| `BURIED_TREASURE` | `buried_treasure` | Overworld | 8 um Block (x+9, z+9) | 30 … 80 | surface | ja | ja |
| `IGLOO` | `igloo` | Overworld | 16 | surface −16 … +8 | surface | ja | nein |
| `OCEAN_RUIN` | `ocean_ruin_cold`, `ocean_ruin_warm` | Overworld | 24 | 20 … 80 | surface | ja | nein |
| `RUINED_PORTAL` | `ruined_portal`, `ruined_portal_desert/jungle/swamp/mountain/ocean/nether` | Overworld, Nether | 24 | ganze Welthöhe | surface (Nether y 64) | ja | ja |
| `FORTRESS` | `fortress` | Nether | 128 | 30 … 100 | y 64 | ja | ja |
| `BASTION` | `bastion_remnant` | Nether | 64 | 20 … 120 | y 64 | ja | ja |
| `END_CITY` | `end_city` | End | 128 | 50 … 200 | y 64 | ja | ja |

Radius = waagerecht von der Mitte des Start-Chunks. Startwerte; nach der Singleplayer-Prüfung (Task 8) darf der Umsetzende sie ändern.

Structure-Sets (`data/minecraft/worldgen/structure_set/<name>.json`): `villages`, `mineshafts`, `ancient_cities`, `trial_chambers`, `strongholds`, `woodland_mansions`, `pillager_outposts`, `desert_pyramids`, `jungle_temples`, `shipwrecks`, `buried_treasures`, `igloos`, `ocean_ruins`, `ruined_portals`, `nether_complexes`, `end_cities`.

## Review Focus

- **Negative Koordinaten:** Regionen mit `Math.floorDiv`, nicht `/`; Chunk (−1, −1) gehört zur Region (−1, −1). Test in Task 2 (`negativeChunksUseFloorDivRegions`) und Testdaten mit negativen Koordinaten.
- **Dimensionswechsel:** Ein im Overworld gesehener Start bestätigt keinen Nether-Kandidaten mit gleichen Chunk-Koordinaten. Test in Task 3 (`seenStartsAreKeptPerDimension`).
- **Kaputte oder von Hand bearbeitete `seeds.json`:** lädt leer, kein Absturz, Datei wird nach `seeds.json.corrupt` verschoben. Test in Task 4 (`corruptFileLoadsEmptyAndIsKept`).
- **Seed kommt, während Chunks schon geladen sind** (`.sh seed` oder SeedCracker X mitten im Flug): die geladenen Chunks werden sofort nachgetragen, sonst filtert nichts, bis sie neu kommen. Test in Task 3 (`startSeenAfterConstructionIsConfirmed`) für die Logik, Nachtragen in Task 6, In-game-Punkt in Task 8.
- **Serverwechsel:** Der Seed von Server A gilt nie auf Server B, auch nicht der alte `world-seed`-Wert für einen zweiten Server. Test in Task 4 (`legacySeedGoesToTheFirstServerOnly`).

---

### Task 1: Worldgen-Daten aus dem Jar

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/structures/Placement.java`
- Create: `src/main/java/com/stashhunter/stashhunter/structures/RandomSpread.java`
- Create: `src/main/java/com/stashhunter/stashhunter/structures/ConcentricRings.java`
- Create: `src/main/java/com/stashhunter/stashhunter/structures/FrequencyReduction.java`
- Create: `src/main/java/com/stashhunter/stashhunter/structures/WeightedStructure.java`
- Create: `src/main/java/com/stashhunter/stashhunter/structures/StructureSet.java`
- Create: `src/main/java/com/stashhunter/stashhunter/structures/WorldgenData.java`
- Test: `src/test/java/com/stashhunter/stashhunter/structures/WorldgenDataTest.java`

**Interfaces:**
- Produces:
  - `sealed interface Placement permits RandomSpread, ConcentricRings`
  - `record RandomSpread(int spacing, int separation, int salt, boolean triangular, float frequency, FrequencyReduction reduction, String exclusionSet, int exclusionChunks) implements Placement` (`exclusionSet` `null` ohne Ausschlusszone)
  - `record ConcentricRings(int distance, int count, int spread) implements Placement`
  - `enum FrequencyReduction { DEFAULT, LEGACY_TYPE_1, LEGACY_TYPE_2, LEGACY_TYPE_3 }`
  - `record WeightedStructure(String id, int weight)` (`id` mit Namespace, z. B. `"minecraft:village_plains"`)
  - `record StructureSet(String name, Placement placement, List<WeightedStructure> structures)` (`name` z. B. `"minecraft:villages"`)
  - `final class WorldgenData`: `static final List<String> SETS` (die 16 Namen oben), `static Optional<WorldgenData> loadFromJar()` (leer + `LOG.warn`, wenn ein Set oder Tag fehlt/kaputt ist), `List<StructureSet> sets()`, `StructureSet set(String name)`, `Set<String> biomesOf(String structureId)`, package-private `static StructureSet parseSet(String name, JsonObject json)`.

JSON-Felder: `placement.type` (`minecraft:random_spread` | `minecraft:concentric_rings`), `spacing`, `separation`, `salt`, `spread_type` (Default linear), `frequency` (Default 1), `frequency_reduction_method` (Default `default`), `exclusion_zone.other_set`/`chunk_count`, `distance`/`count`/`spread`; `structures[].structure`/`weight`. Biome je Structure aus `data/minecraft/worldgen/structure/<id>.json`, Feld `biomes` (String-Tag `#…`, einzelne ID oder Liste), Tags aus `data/minecraft/tags/worldgen/biome/<pfad>.json` rekursiv auflösen (`values`-Einträge als String oder `{ "id": …, "required": … }`). Lesen über `WorldgenData.class.getClassLoader().getResourceAsStream(...)`.

- [ ] **Step 1: Failing tests schreiben**

```java
@Test void allSetsLoadFromThe263Jar()          // loadFromJar() present, sets().size() == 16
@Test void villagesSpacing()                    // set("minecraft:villages"): RandomSpread 34/8, salt 10387312, linear
@Test void mineshaftsUseLegacyType3Frequency()  // reduction LEGACY_TYPE_3, frequency 0.004f
@Test void outpostsAreExcludedNearVillages()    // exclusionSet "minecraft:villages", exclusionChunks 10
@Test void strongholdsAreConcentricRings()      // ConcentricRings(32, 128, 3)
@Test void netherComplexesHoldFortressAndBastion() // ids {fortress, bastion_remnant}, weights {2, 3}
@Test void biomeTagsResolveNested()             // biomesOf("minecraft:village_plains") contains "minecraft:plains"
@Test void ancientCityNeedsDeepDark()           // biomesOf("minecraft:ancient_city") == {"minecraft:deep_dark"}
@Test void bastionIsNotInBasaltDeltas()         // bastion ohne, fortress mit "minecraft:basalt_deltas"
@Test void parseSetAppliesDefaults()            // inline JSON nur mit spacing/separation/salt → linear, 1.0f, DEFAULT, exclusionSet null
```

Die Erwartungswerte oben sind die bekannten Vanilla-Werte. Weicht ein Wert im 26.3-Jar ab, gilt der Jar-Wert; Test anpassen und im Commit nennen.

- [ ] **Step 2: Fehlschlag sehen** — Run: `./gradlew test --tests '*WorldgenDataTest'` — Expected: FAIL (Klassen fehlen)
- [ ] **Step 3: Records, Enum und `WorldgenData` implementieren** (Gson `JsonParser`)
- [ ] **Step 4: Grün** — gleicher Befehl — Expected: PASS
- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/stashhunter/stashhunter/structures src/test/java/com/stashhunter/stashhunter/structures
git commit -m "Read structure sets and biome tags from the Minecraft jar"
```

### Task 2: Vanilla-Platzierung nachrechnen

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/structures/WorldgenRandoms.java`
- Create: `src/main/java/com/stashhunter/stashhunter/structures/SpreadPlacement.java`
- Create: `src/main/java/com/stashhunter/stashhunter/structures/RingPlacement.java`
- Create: `src/main/java/com/stashhunter/stashhunter/structures/StructurePick.java`
- Create: `src/test/resources/structure-locator/locate.mcfunction`
- Create: `src/test/resources/structure-locator/seed-20261128.txt`
- Test: `src/test/java/com/stashhunter/stashhunter/structures/PlacementTest.java`

**Interfaces:**
- Consumes: Task 1.
- Produces (Chunk-Positionen als `long` von `ChunkPos.pack`):
  - `WorldgenRandoms`: `static Random largeFeatureWithSalt(long seed, int x, int z, int salt)`, `static Random largeFeature(long seed, int x, int z)` — `java.util.Random` ist dasselbe LCG wie Vanillas `LegacyRandomSource` (`nextInt`, `nextLong`, `nextFloat`, `nextDouble`).
  - `SpreadPlacement`: `static long potentialStart(long seed, RandomSpread p, int chunkX, int chunkZ)`, `static boolean passesFrequency(long seed, RandomSpread p, int chunkX, int chunkZ)`, `static boolean isStart(long seed, RandomSpread p, int chunkX, int chunkZ, Function<String, RandomSpread> otherSets)` (Potential-Chunk == Chunk, Frequenz, keine Ausschlusszone).
  - `RingPlacement`: `static List<Long> positions(long seed, ConcentricRings p)` — Ring-Positionen ohne Biom-Suche.
  - `StructurePick`: `static Optional<String> pick(long seed, int chunkX, int chunkZ, List<WeightedStructure> entries, Predicate<String> biomeValid)`.

Alle vier aus dem 26.3-Code portieren (Loom-Quellen, `./gradlew genSources`), nicht aus dem Gedächtnis: `RandomSpreadStructurePlacement.getPotentialStructureChunk`, `StructurePlacement.isStructureChunk` mit `FrequencyReductionMethod` und `isPlacementForbidden`/`ChunkGeneratorStructureState.hasStructureChunkInRange`, `ChunkGeneratorStructureState.generateRingPositions` (ohne `findBiomeHorizontal`, aber jedes `fork()` verbraucht ein `nextLong()`), `ChunkGenerator`-Auswahl unter mehreren Structures eines Sets (gewichteter Zug, ungültige entfernen, weiterziehen). Quelle je Methode als Kommentar nennen.

- [ ] **Step 1: Testdaten erzeugen (braucht den Nutzer)**

`locate.mcfunction` anlegen: für Seed `20261128` je Typ von den Ursprüngen `0 0`, `3000 3000`, `-3000 3000`, `3000 -3000`, `-3000 -3000` ein `execute in <dim> positioned <x> 64 <z> run locate structure <id>` für `minecraft:village_plains`, `minecraft:mineshaft`, `minecraft:ancient_city`, `minecraft:trial_chambers`, `minecraft:stronghold`, `minecraft:pillager_outpost`, `minecraft:mansion`, `minecraft:desert_pyramid`, `minecraft:jungle_pyramid`, `minecraft:shipwreck`, `minecraft:buried_treasure`, `minecraft:ruined_portal`, `minecraft:igloo`, `minecraft:ocean_ruin_cold` (Overworld), `minecraft:fortress`, `minecraft:bastion_remnant` (`minecraft:the_nether`), `minecraft:end_city` (`minecraft:the_end`, Ursprünge `1500 0`, `-1500 0`, `0 1500`, `0 -1500`).

Den Nutzer bitten: Singleplayer-Welt 26.3 mit Seed `20261128` und Cheats anlegen, die Funktion als Datapack (`<welt>/datapacks/fixtures/data/fixtures/function/locate.mcfunction` plus `pack.mcmeta`) einspielen, `/reload`, `/function fixtures:locate`, dann `logs/latest.log` geben. Daraus `seed-20261128.txt` schreiben, eine Zeile je Ergebnis: `<Overworld|Nether|End> <structure-id> <blockX> <blockZ>` (Koordinaten aus „is at [x, ~, z]“). Kein Dedicated Server: dessen `eula=true` hieße, Mojangs EULA für den Nutzer anzunehmen.

- [ ] **Step 2: Failing tests schreiben**

```java
@Test void everyLocatedStructureIsAStart()        // Fixture außer stronghold: isStart(seed, set, floorDiv(x,16), floorDiv(z,16), …) für das Set der Structure (buried_treasure: Locate zeigt Block x+9/z+9, floorDiv bleibt im Chunk)
@Test void onePotentialStartPerRegion()           // villages, Region (0,0): genau ein Chunk in 0..33 × 0..33 mit potentialStart == Chunk
@Test void negativeChunksUseFloorDivRegions()     // potentialStart(seed, villages, -1, -1) == potentialStart(seed, villages, -34, -34)
@Test void outpostNextToVillageStartIsForbidden() // erster Outpost-Potential-Chunk mit Village-Start ≤ 10 Chunks → isStart false
@Test void strongholdsLieNearRingPositions()      // jede Stronghold-Fixture ≤ 112 + 16 Blöcke von einer RingPlacement-Position
@Test void ringPositionCount()                    // positions(seed, strongholds).size() == 128
@Test void basaltDeltasAlwaysPickFortress()       // nether_complexes, Biom basalt_deltas, 200 Chunks → nie bastion_remnant, immer fortress
@Test void plainsPickPlainsVillage()              // villages, biomeValid nur für village_plains → "minecraft:village_plains"
@Test void noValidBiomeIsEmpty()                  // biomeValid immer false → Optional.empty()
```

- [ ] **Step 3: Fehlschlag sehen** — Run: `./gradlew test --tests '*PlacementTest'` — Expected: FAIL
- [ ] **Step 4: Die vier Klassen portieren**
- [ ] **Step 5: Grün** — gleicher Befehl — Expected: PASS
- [ ] **Step 6: Commit**

```bash
git add src/main/java/com/stashhunter/stashhunter/structures src/test/java/com/stashhunter/stashhunter/structures src/test/resources/structure-locator
git commit -m "Compute vanilla structure start chunks from the seed"
```

### Task 3: Locator: Bestätigung, Treffer, Selbstprüfung

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/structures/StructureKind.java`
- Create: `src/main/java/com/stashhunter/stashhunter/structures/BiomeSampler.java`
- Create: `src/main/java/com/stashhunter/stashhunter/structures/StructureHit.java`
- Create: `src/main/java/com/stashhunter/stashhunter/structures/PlacementCheck.java`
- Create: `src/main/java/com/stashhunter/stashhunter/structures/StructureLocator.java`
- Test: `src/test/java/com/stashhunter/stashhunter/structures/StructureLocatorTest.java`
- Test: `src/test/java/com/stashhunter/stashhunter/structures/PlacementCheckTest.java`

**Interfaces:**
- Consumes: Tasks 1–2.
- Produces:
  - `enum StructureKind` mit den Zeilen der Tabelle: `String label()` (englisch, z. B. `"village"`, `"ancient city"`), `Set<Dimension> dimensions()`, `int radius()`, `boolean filters()`, `boolean judged()`, `boolean inHeightRange(int y, int startSurfaceY)`, `OptionalInt sampleY()` (leer = surface), `static Optional<StructureKind> of(String structureId)` (leer für Structures außerhalb des Umfangs).
  - `interface BiomeSampler { String biomeAt(int y); int surfaceY(); }` — Biom-ID mit Namespace in der Mitte des Chunks.
  - `record StructureHit(StructureKind kind, long startChunk)`
  - `PlacementCheck`: `void record(boolean evidence)`, `int judged()`, `int withEvidence()`, `boolean mismatch()` — `judged() >= MIN_JUDGED && withEvidence() < MIN_RATE * judged()`, `MIN_JUDGED = 10`, `MIN_RATE = 0.30`.
  - `StructureLocator`:
    - `StructureLocator(long seed, WorldgenData data)`
    - `void setOldGeneration(BiPredicate<Dimension, Long> oldGeneration)` (Default: nie alt)
    - `void chunkSeen(Dimension dim, int chunkX, int chunkZ, BiomeSampler biomes)` — ist der Chunk Start eines Sets dieser Dimension, `StructurePick.pick` mit `biomeValid = id -> data.biomesOf(id).contains(biomes.biomeAt(probe))`; Ergebnis (Kind + `surfaceY` oder „kein Start“) merken. Höchstens 65 536 Starts pro Dimension, die ältesten fliegen.
    - `Optional<StructureHit> structureAt(Dimension dim, BlockPos pos)` — erster bestätigte Start mit `filters()`, Radius und Höhenbereich passend, nicht alt.
    - `boolean hasOpenCandidateNear(Dimension dim, BlockPos pos)` — ein Start (`isStart`) eines Sets dieser Dimension, dessen größter Radius `pos` erreicht und dessen Chunk nie gesehen wurde.
    - `boolean judge(Dimension dim, LongPredicate chunkScanned, EvidenceSource evidence)` — beurteilt jeden noch unbeurteilten bestätigten Start mit `judged()`, dessen 5×5 Chunks alle gescannt sind; `true`, wenn dieser Aufruf `mismatch()` erstmals wahr macht.
    - `interface EvidenceSource { boolean hasEvidence(StructureKind kind, BlockPos min, BlockPos max); }`
    - `PlacementCheck check()`

Strongholds: `RingPlacement.positions` einmal im Konstruktor; jede Position ist bestätigt (Vanilla erzeugt sie immer), braucht kein `chunkSeen`. Mögliche Starts je Set und Region zwischenspeichern (höchstens 16 384 pro Set), sodass nur neue Regionen Rechenzeit kosten.

- [ ] **Step 1: Failing tests schreiben** (Start-Chunks für den Test über `SpreadPlacement.isStart` nahe 0,0 suchen; Sampler als Lambda)

```java
// PlacementCheckTest
@Test void nineWithoutEvidenceIsNoMismatchYet()   // 9× record(false) → !mismatch
@Test void tenWithTwoHitsIsAMismatch()           // 8× false, 2× true → mismatch
@Test void exactlyThirtyPercentIsFine()           // 7× false, 3× true → !mismatch

// StructureLocatorTest
@Test void chestInConfirmedVillageIsAHit()        // Village-Start gesehen (plains), Kiste 20 Blöcke von der Chunk-Mitte auf surface+2 → hit VILLAGE
@Test void unseenStartNeverFilters()              // gleicher Start, kein chunkSeen → empty; hasOpenCandidateNear true
@Test void wrongBiomeIsNoStart()                  // Start gesehen mit "minecraft:the_void" → empty; hasOpenCandidateNear false
@Test void outsideRadiusOrHeightIsNoHit()         // 120 Blöcke weg → empty; Kiste auf y -40 → empty
@Test void oldGenerationStartDoesNotFilter()      // setOldGeneration(true für den Start) → empty
@Test void mineshaftNeverFilters()                // Mineshaft-Start gesehen, Kiste daneben → empty
@Test void strongholdIsConfirmedWithoutChunk()     // Kiste y 20 an einer Ring-Position → hit STRONGHOLD
@Test void seenStartsAreKeptPerDimension()         // Start im Overworld gesehen → structureAt(Nether, gleiche Position) empty
@Test void startSeenAfterConstructionIsConfirmed() // neuer Locator, erst structureAt (empty), dann chunkSeen, dann hit
@Test void judgeWaitsForTheWholeArea()             // bestätigter Bastion-Start, 24 von 25 Chunks gescannt → check().judged()==0
@Test void judgeRecordsEvidence()                  // alle gescannt, Evidence true → judged 1, withEvidence 1
@Test void villagesAreNotJudged()                  // bestätigter Village-Start, alles gescannt → judged 0
@Test void judgeReportsMismatchOnce()              // 10 Starts ohne Beleg → genau ein judge-Aufruf liefert true
```

- [ ] **Step 2: Fehlschlag sehen** — Run: `./gradlew test --tests '*StructureLocatorTest' --tests '*PlacementCheckTest'` — Expected: FAIL
- [ ] **Step 3: Implementieren**
- [ ] **Step 4: Grün** — gleicher Befehl — Expected: PASS
- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/stashhunter/stashhunter/structures src/test/java/com/stashhunter/stashhunter/structures
git commit -m "Confirm structure starts by biome and look up structure containers"
```

### Task 4: Seed-Speicher pro Server

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/structures/SeedSource.java`
- Create: `src/main/java/com/stashhunter/stashhunter/structures/ResolvedSeed.java`
- Create: `src/main/java/com/stashhunter/stashhunter/structures/SeedStore.java`
- Test: `src/test/java/com/stashhunter/stashhunter/structures/SeedStoreTest.java`

**Interfaces:**
- Consumes: `AtomicFiles`, `SlimeChunks.parseSeed`.
- Produces:
  - `enum SeedSource { MANUAL, SEEDCRACKER, SINGLEPLAYER }` mit `String label()` → `"manual"`, `"SeedCracker X"`, `"singleplayer"`.
  - `record ResolvedSeed(long seed, SeedSource source)`
  - `SeedStore`: `static SeedStore load(Path file)`, `Optional<ResolvedSeed> resolve(String server, OptionalLong singleplayer)`, `void setManual(String server, long seed)`, `void setSeedCracker(String server, long seed)`, `void clear(String server)` (manual und SeedCracker-Seed, Mismatch-Flag), `boolean mismatch(String server)`, `void setMismatch(String server, boolean value)`, `Optional<Long> migrateLegacy(String server, String legacyText)` (nur wenn der Server keinen gespeicherten Seed hat und der Text ein Seed ist; speichert als manual).
  - Jede Änderung speichert sofort (`AtomicFiles.write`, JSON `{"<server>": {"manual": "<n>", "seedcracker": "<n>", "mismatch": false}}`, Zahlen als String). Ändert `setManual`/`setSeedCracker` den aufgelösten Seed, wird `mismatch` zurückgesetzt.

- [ ] **Step 1: Failing tests schreiben** (`@TempDir`)

```java
@Test void manualBeatsSeedCrackerBeatsSingleplayer()
@Test void serversAreSeparate()                   // setManual("a", 1) → resolve("b", empty) empty
@Test void survivesReload()                       // setSeedCracker, neu laden → SEEDCRACKER, gleicher Seed
@Test void clearRemovesStoredSeedsButNotSingleplayer() // clear → resolve(server, of(7)) == (7, SINGLEPLAYER)
@Test void newSeedResetsMismatch()                // setMismatch(true), setManual anderer Seed → !mismatch
@Test void sameSeedKeepsMismatch()                // setMismatch(true), setSeedCracker gleicher Seed → mismatch
@Test void corruptFileLoadsEmptyAndIsKept()       // Datei "{nope" → load leer, seeds.json.corrupt existiert
@Test void legacySeedGoesToTheFirstServerOnly()   // migrateLegacy("a", "123") == 123; danach hat "b" nichts
@Test void legacySeedDoesNotOverwrite()           // setManual("a", 5), migrateLegacy("a", "123") empty, Seed bleibt 5
@Test void negativeAndTextSeedsParseLikeCreateWorld() // "-4530634556500121041" → genau dieser Wert; "abc" → "abc".hashCode()
```

- [ ] **Step 2: Fehlschlag sehen** — Run: `./gradlew test --tests '*SeedStoreTest'` — Expected: FAIL
- [ ] **Step 3: Implementieren**
- [ ] **Step 4: Grün** — gleicher Befehl — Expected: PASS
- [ ] **Step 5: Commit** — `git commit -m "Store the world seed per server"`

### Task 5: Seed-Filter im Container-Filter

**Files:**
- Modify: `src/main/java/com/stashhunter/stashhunter/signals/ContainerFilter.java`
- Modify: `src/main/java/com/stashhunter/stashhunter/signals/Candidate.java`
- Modify: `src/main/java/com/stashhunter/stashhunter/signals/SignalClusterer.java` (`build`)
- Modify: `src/main/java/com/stashhunter/stashhunter/signals/ScanDiagnostics.java`
- Modify: `src/main/java/com/stashhunter/stashhunter/signals/DiagnosticsLog.java`
- Modify: `src/main/java/com/stashhunter/stashhunter/signals/ClassicRule.java`
- Test: `src/test/java/com/stashhunter/stashhunter/signals/SignalClustererTest.java`, `ScanDiagnosticsTest.java`, `DiagnosticsLogTest.java`, `ClassicRuleTest.java`

**Interfaces:**
- Produces:
  - `ContainerFilter`: `default String seedStructureAt(BlockPos container) { return null; }` — Label des Strukturtyps oder `null`.
  - `Candidate`: neue letzte Komponente `Map<String, Integer> seedStructures` (entfernte Container je Label).
  - `SignalClusterer.build`: innerhalb `filterNaturalStructures()` **vor** der Dungeon-Prüfung jeden Container mit `seedStructureAt != null` als `STRUCTURE_SEED` entfernen und in `seedStructures` zählen; Dungeon, Shape und Spawner-Nähe laufen danach nur auf den übrigen Containern.
  - `ScanDiagnostics.rejectedBySeed(String label)` — zählt wie `rejected(STRUCTURE_SEED)` und je Label; Zeile `"structure (seed): <n> (<label> <k>, …)"` statt `"structure (seed): <n>"`.
  - `DiagnosticsLog.candidate(String dimension, BlockPos center, List<Signal> signals, Rejection reason, String detail)` — Grund-Spalte `STRUCTURE_SEED:<label>` (Leerzeichen im Label durch `_`); die bisherige Methode ruft sie mit `null`.
  - `ClassicRule`: `RELAXED_VOLUME_FACTOR = 4`, `RELAXED_DENSITY_DIVISOR = 4`, `static boolean hasStashShape(List<BlockPos> cluster, Settings settings, boolean relaxed)`; die bisherige Methode ruft sie mit `false`.

- [ ] **Step 1: Failing tests schreiben**

```java
// SignalClustererTest (Filter-Fake mit seedStructureAt für x < 100 → "village")
@Test void containersInSeedStructureAreFiltered()  // 6 CHEST bei x 10..15 → kept leer, filtered[STRUCTURE_SEED]==6, seedStructures {"village": 6}
@Test void shulkerInSeedStructureStays()           // SHULKER_BOX bei x 10 → bleibt in signals
@Test void containersOutsideStayAndKeepTheirChecks() // 6 dichte CHEST bei x 500 → kept 6
@Test void seedFilterNeedsTheStructureFilter()      // filterNaturalStructures false → nichts entfernt
// ScanDiagnosticsTest
@Test void seedRejectionsNameTheStructure()         // rejectedBySeed("village") ×2, ("ancient city") → "structure (seed): 3 (village 2, ancient city 1)"
// DiagnosticsLogTest
@Test void seedDetailIsWrittenWithTheReason()       // Zeile enthält "STRUCTURE_SEED:ancient_city"
// ClassicRuleTest
@Test void relaxedShapeAcceptsBiggerSparserClusters() // 10 Blöcke, Volumen 3 × maxVolume → normal false, relaxed true
```

- [ ] **Step 2: Fehlschlag sehen** — Run: `./gradlew test --tests '*SignalClustererTest' --tests '*ScanDiagnosticsTest' --tests '*DiagnosticsLogTest' --tests '*ClassicRuleTest'` — Expected: FAIL
- [ ] **Step 3: Implementieren** (übrige Aufrufer von `new Candidate(...)` mit `Map.of()` ergänzen)
- [ ] **Step 4: Grün** — Run: `./gradlew test` — Expected: alle Tests PASS
- [ ] **Step 5: Commit** — `git commit -m "Filter containers inside seed structures before the other structure checks"`

### Task 6: Seed-Quellen: SeedService, SeedCracker X, `.sh seed`, slime-chunks

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/structures/SeedService.java`
- Create: `src/main/java/com/stashhunter/stashhunter/structures/ChunkBiomes.java`
- Create: `src/main/java/com/stashhunter/stashhunter/seedcracker/SeedCrackerEntrypoint.java`
- Modify: `src/main/java/com/stashhunter/stashhunter/StashHunter.java` (`SeedService.init()` nach `Config.load()`)
- Modify: `src/main/java/com/stashhunter/stashhunter/commands/StashHunterCommand.java` (`seed`, Hilfe-Text)
- Modify: `src/main/java/com/stashhunter/stashhunter/modules/SlimeChunkOverlay.java`
- Modify: `build.gradle.kts`, `gradle.properties`, `src/main/resources/fabric.mod.json`

**Interfaces:**
- Consumes: Tasks 1–4, `ServerKey.current()`.
- Produces (`SeedService`, statisch, Client-Thread):
  - `static void init()` — Datei laden, `WorldgenData.loadFromJar()` einmal, auf `MeteorClient.EVENT_BUS` anmelden.
  - `static Optional<ResolvedSeed> resolved()`, `static OptionalLong seed()`
  - `static StructureLocator locator()` — `null` ohne Seed, ohne Worldgen-Daten oder bei `mismatch` dieses Servers. Neu erzeugt, wenn sich der aufgelöste Seed ändert.
  - `static void setManual(long seed)`, `static void clear()`, `static void fromSeedCracker(long seed)`, `static void reportMismatch()` (setzt das Flag im Speicher).
- `ChunkBiomes implements BiomeSampler` über einen `LevelChunk` (Mitte x+8/z+8, `getNoiseBiome` mit Quart-Koordinaten, Biom-ID mit Namespace; `surfaceY` aus `Heightmap.Types.MOTION_BLOCKING`).

Ereignisse:
- `ChunkDataEvent` → `locator().chunkSeen(dim, x, z, new ChunkBiomes(chunk))`, wenn ein Locator existiert.
- Neuer Locator (Seed gesetzt, SeedCracker X, Beitritt) → alle geladenen Chunks im Umkreis der Render-Distanz nachtragen (`mc.level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false)`, `null` überspringen).
- `GameJoinedEvent` → Server-Schlüssel neu, Locator neu; Altwert migrieren: `world-seed` aus `slime-chunks` nicht leer → `SeedStore.migrateLegacy`; bei Erfolg Chat `"Assigned the old slime-chunks world-seed to <server>."`; danach Setting leeren (auch wenn der Server schon einen Seed hatte).
- `GameLeftEvent` → Locator verwerfen.
- Old-Generation: `NewerNewChunks` aktiv, Dimension gleich der aktuellen und `isOldGenerationChunk` → alt.

`.sh seed` (Brigadier, Argument `StringArgumentType.word()`):
- `.sh seed` → `"World seed: set (<source label>)"` bzw. `"No world seed - use .sh seed <seed>"`; zweite Zeile `"Seed structure filter: on"` / `"off (use-seed-structures)"` / `"off (seed placement does not match this server)"` / `"off (no structure data)"`.
- `.sh seed show` → `"World seed: <n> (<source label>)"`.
- `.sh seed clear` → `"World seed cleared for <server>."` (Singleplayer-Seed gilt weiter).
- `.sh seed <seed>` → `SlimeChunks.parseSeed`, `"World seed set for <server>."` (Seed nicht nennen).

SeedCracker X:
- `gradle.properties`: `seedcrackerx_version=<neueste Version von modrinth.com/mod/seedcrackerx/versions>`; `build.gradle.kts`: `compileOnly("maven.modrinth:seedcrackerx:${…}")` mit Kommentar wie bei Xaero.
- `fabric.mod.json`: `"seedcrackerx": ["com.stashhunter.stashhunter.seedcracker.SeedCrackerEntrypoint"]` unter `entrypoints`, `"seedcrackerx": "*"` unter `suggests`.
- `SeedCrackerEntrypoint implements SeedCrackerAPI`: `pushWorldSeed(long seed)` → `Minecraft.getInstance().execute(() -> SeedService.fromSeedCracker(seed))`; dort Chat `"World seed received from SeedCracker X"`.

`slime-chunks`: Seed aus `SeedService.seed()`; `world-seed` bleibt als unsichtbares Setting (`.visible(() -> false)`, Beschreibung „Deprecated, moved to .sh seed“), nur noch für die Migration gelesen; Warnung `"No world seed - use .sh seed <seed>"`.

- [ ] **Step 1: SeedCracker-X-API prüfen** — Run: `./gradlew dependencies --configuration compileClasspath` und `javap -cp <seedcrackerx-jar> kaptainwutax.seedcrackerX.api.SeedCrackerAPI` — Expected: Interface mit `void pushWorldSeed(long)`. Weicht es ab, Entrypoint an die echte API anpassen und im Commit nennen.
- [ ] **Step 2: Gradle, `fabric.mod.json`, Entrypoint**
- [ ] **Step 3: `SeedService`, `ChunkBiomes`, Init**
- [ ] **Step 4: `.sh seed` und `slime-chunks`**
- [ ] **Step 5: Build** — Run: `./gradlew build` — Expected: `BUILD SUCCESSFUL`, alle Tests grün; `git grep -n "seedcrackerx" src/main/resources/fabric.mod.json` zeigt Entrypoint und `suggests`.
- [ ] **Step 6: Commit** — `git commit -m "Take the world seed from SeedCracker X, singleplayer or .sh seed"`

### Task 7: Einbindung in `stash-hunter`

**Files:**
- Modify: `src/main/java/com/stashhunter/stashhunter/modules/StashHunterModule.java` (Settings; `ContainerFilter` in `findStashes`; `hasStashShape`; `processCandidate`/`diagnose`; Aufruf von `judge` nach `findStashes`)

**Interfaces:**
- Consumes: Tasks 3, 5, 6.
- Produces: Settings in `sgGeneral` direkt nach `filter-natural-structures`, beide `.visible(filterNaturalStructures::get)`:
  - `use-seed-structures` (true): „Uses the world seed (.sh seed, SeedCracker X or singleplayer) to drop containers inside vanilla structures. Not in classic sensitivity.“
  - `relax-with-seed` (true): „With a world seed, allows bigger and sparser container groups, unless an unconfirmed structure is nearby. Not in classic sensitivity.“

Ablauf:
- `StructureLocator locator = useSeedStructures.get() ? SeedService.locator() : null` einmal pro `findStashes` (nicht in `classic`).
- `seedStructureAt(pos)` → `locator == null ? null : locator.structureAt(dim, pos).map(h -> h.kind().label()).orElse(null)`.
- `hasStashShape(blocks)` → `ClassicRule.hasStashShape(blocks, classicSettings(), relaxed)` mit `relaxed = locator != null && relaxWithSeed.get() && !locator.hasOpenCandidateNear(dim, center(blocks))`. `findStashesClassic` und der Classic-Weg bleiben bei `relaxed = false`.
- `processCandidate`: für `STRUCTURE_SEED` je Label in `candidate.seedStructures()` `diagnostics.rejectedBySeed(label)` und Log-Zeile mit `detail = label` (Dedupe-Schlüssel in `diagnose` um das Label erweitern), andere Gründe wie bisher.
- Nach `findStashes`: `locator.judge(dim, chunk -> !scanSchedule.isDue(dimension, getX(chunk), getZ(chunk), now), evidence)`; `evidence` = `signalIndex`/`entityIndex` enthalten im Bereich ein CONTAINER-Signal oder `CHEST_MINECART`, oder `spawnerIndex` einen Spawner. Liefert `judge` `true`: `SeedService.reportMismatch()` und Chat-Warnung aus den Global Constraints.

- [ ] **Step 1: Settings anlegen**
- [ ] **Step 2: Filter, Lockerung und Diagnose umstellen**
- [ ] **Step 3: Selbstprüfung anschließen**
- [ ] **Step 4: Build** — Run: `./gradlew build` — Expected: `BUILD SUCCESSFUL`, alle Tests grün
- [ ] **Step 5: Commit** — `git commit -m "Drop seed structure containers and relax the shape check with a seed"`

### Task 8: Doku und In-game-Checkliste

**Files:**
- Modify: `README.md` (*How it works* → Struktur-Locator; *Commands* → `.sh seed`; *Modules and settings* → `use-seed-structures`, `relax-with-seed`, `slime-chunks` ohne `world-seed`; *Files it creates* → `seeds.json`; Credits/optionale Mods → SeedCracker X)
- Modify: `CHANGELOG.md` (`[Unreleased]`: *Added* Locator, `.sh seed`, SeedCracker X; *Changed* `slime-chunks` nutzt `.sh seed`, `world-seed` wird übernommen; *Development* SeedCracker X `compileOnly`)
- Modify: `PLAN.md` (Stand; Abschnitt 1 neue Checkliste „Struktur-Locator“; Abschnitt 3 „Welt-Seed“: 44 erledigt, 45 über SeedCracker X, 47 gestrichen; Abschnitt 5 Eintrag)

**Interfaces:**
- Consumes: Namen aus Tasks 6–7.

- [ ] **Step 1: README und CHANGELOG** nach den tatsächlichen Namen.
- [ ] **Step 2: PLAN.md-Checkliste „Struktur-Locator“** (Singleplayer, Seed bekannt): unveränderte Truhen in Dorf, Ancient City, Trial Chamber, Bastion, Festung, End City, Wüstentempel, Schiffswrack, Vergrabenem Schatz, Ruiniertem Portal → keine Meldung, `.sh diag` zeigt „structure (seed): … (<typ> …)“; 6 dichte Kisten außerhalb jeder Struktur → Stash; Shulker in einem Dorf → Hinweis; dünner Kistenlager-Cluster (zu groß für `max-volume-threshold`) wird mit Seed gemeldet, ohne nicht; `.sh seed` direkt nach dem Betreten mitten in einem Dorf → Filter greift sofort (Nachtragen geladener Chunks); falscher Seed auf einem Server → nach einigen Strukturen Chat „World seed placement does not match this server …“, `.sh seed` zeigt „off (seed placement …)“; `.sh seed clear` schaltet wieder frei; SeedCracker X installiert → „World seed received from SeedCracker X“, `.sh seed` zeigt „SeedCracker X“; ohne SeedCracker X kein Fehler im Log; alter `world-seed`-Wert → beim nächsten Beitritt „Assigned the old slime-chunks world-seed to …“, zweiter Server bekommt ihn nicht; `slime-chunks` ohne Seed → „No world seed - use .sh seed <seed>“; Radien aus der Tabelle stichprobenartig an echten Strukturen prüfen und bei Bedarf anpassen.
- [ ] **Step 3: Prüfen** — Run: `git grep -n "use-seed-structures\|relax-with-seed\|\.sh seed" README.md` — Expected: Treffer in Settings- und Command-Tabelle.
- [ ] **Step 4: Commit** — `git commit -m "Document the seed structure locator"`
