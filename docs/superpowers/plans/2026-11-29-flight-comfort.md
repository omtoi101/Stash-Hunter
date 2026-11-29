# Flug & Komfort Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Längere Flüge ohne Eingreifen: weniger Raketen, verlässlicheres Landen/Starten über Baritone, ein Wächter gegen stilles Hängenbleiben, Pitch40 als Reisemodus, dazu `sign-logger` und `auto-portal`.

**Architecture:** Reine, getestete Entscheidungsklassen in `com.stashhunter.stashhunter.flight` (Zuständigkeiten je `cruise-mode`, Baritone-Optionen sichern/setzen/zurücksetzen, Wächter, Pitch40-Steuerung, geplante Landung) und Hilfen in `utils`/`signals`. `ElytraController` ruft sie auf; der sichere Sinkflug wird aus `AutoElytraRepair` in eine gemeinsame Klasse gezogen. Zwei neue Module mit eigener reiner Logik (`SignLog`, `PortalPlan`).

**Tech Stack:** Java 25, Minecraft 26.3 (Mojang-Namen), Meteor Client 26.3, Baritone 26.3 (optional, über `BaritoneBridge`), JUnit 5, Spotless.

**Spec:** `docs/superpowers/specs/2026-11-28-flight-comfort-design.md`

## Global Constraints

- Branch `port/26.3`, nach Port, Signal-Score, Struktur-Locator und Auswertung. Build: `./gradlew build` mit JDK 25 (`JAVA_HOME` auf `C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot`).
- Unit-Tests ohne Minecraft-Bootstrap: keine Baritone-Klassen, kein `Blocks.*`, `Items.*`, `Level` in getesteter Logik.
- Jeder Baritone-Zugriff nur über `BaritoneBridge` (Soft-Dependency, `isModLoaded`-geschützt).
- Baritone-Optionen des Nutzers sind nach jedem Flugende wieder wie vorher: Stop, Pause, Abschluss, Disconnect (`GameLeftEvent`), Spielende (Shutdown-Hook).
- `elytraAutoJump` wird wie heute **immer** gesichert/gesetzt/zurückgesetzt, unabhängig von `manage-baritone-settings`.
- Neue Werte bei verwalteten Optionen: `elytraConserveFireworks = true`, `elytraFireworkSpeed = baritone-firework-speed`, `elytraMinFireworksBeforeLanding = max(1, low-firework-threshold − 2)`, `elytraAllowEmergencyLand = true`.
- `cruise-mode` ersetzt `use-baritone-pathing`; Migration `true` → `baritone`, `false` → `elytrafly`; ohne alten Wert Default `baritone`, wenn Baritone installiert ist, sonst `elytrafly`.
- Wächter: nie Endlosschleifen; Zähler pro Phase, zurückgesetzt nach echtem Fortschritt; gibt er in der Luft auf, wird sicher gelandet und erst am Boden pausiert. Chat und Discord: `"Flight stuck while <phase> - paused"` (Phasen `travelling`, `landing`, `taking off`, `repairing`).
- Neue Module `sign-logger`, `auto-portal`: Default aus, Kategorie Stash-Hunter. Clean-room-Köpfe: `sign-logger` „Idee aus Stardust (SignHistorian), kein Code übernommen“, Pitch40 „Idee aus jeff mod (Pitch40Util), kein Code übernommen“.
- Setting-Namen und Chat-Texte englisch.

### Festlegungen dieses Plans (Spec überlässt sie dem Umsetzenden)

| Wert | Festlegung |
|---|---|
| `baritone-firework-speed` | 0.9 Blöcke/Tick (0.5–1.5; Baritone-Default 1.2) |
| `watchdog-retries` | 3 (1–10) |
| Fristen des Wächters | Reisen 600 Ticks, Landen 600, Start 400, Reparatur 6000 (ohne Zustandswechsel) |
| Fortschritt | Reisen: Ziel-Abstand ≥ 8 Blöcke kleiner als bei der letzten Marke oder Ziel gewechselt; Landen: ≥ 4 Blöcke tiefer oder am Boden; Start: `isFallFlying` und ≥ 8 Blöcke über der Start-Höhe; Reparatur: Zustand gewechselt |
| `pitch40-altitude` / `pitch40-min-altitude` | 320 / 240 |
| Pitch40-Winkel | Steigen −40°, Sinken +35°; Wechsel auf Steigen ab 32 B/s, auf Sinken unter 12 B/s |
| `auto-firework` | `min-altitude-loss` 4 Blöcke, Prüfspanne 40 Ticks (fest) |
| `sign-logger`-Datei | `meteor-client/StashHunter/signs/<ServerKey>.txt` |
| AutoPortal-Rahmen | 4 × 5 mit Ecken (14 Obsidian): Ecken tragen die Seitensäulen und die obere Reihe beim Setzen |

Startwerte; der Umsetzende darf sie nach dem In-game-Test (Task 10) ändern.

## Review Focus

- **Baritone nicht installiert, `cruise-mode` steht auf `baritone`** (Config von einem anderen Rechner): Flug läuft mit ElytraFly wie heute, keine Exception, Chat-Hinweis einmal. Test in Task 1 (`baritoneModeWithoutBaritoneFallsBackToElytraFly`).
- **Pause und sofortiges Resume:** Originalwerte werden nicht mit den eigenen Werten überschrieben (zweites `apply` vor `restore`). Test in Task 2 (`secondApplyKeepsTheUsersOriginals`).
- **Ältere Baritone-Version ohne eine der Optionen:** übrige Optionen werden gesetzt und zurückgesetzt, keine Exception. Test in Task 2 (`missingOptionIsSkipped`).
- **Wegpunktwechsel kurz vor Fristende und Trail-Following** (Ziel springt ständig): kein Fehlalarm. Test in Task 3 (`targetChangeCountsAsProgress`).
- **Sehr langer, aber echter Reparatur-Zustand** (viele XP-Flaschen): kein Alarm, solange der Zustand innerhalb der Frist wechselt bzw. die Frist nicht überschritten ist. Test in Task 3 (`longRepairWithinDeadlineIsFine`).

---

### Task 1: `cruise-mode` und Zuständigkeiten

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/flight/CruiseMode.java`
- Create: `src/main/java/com/stashhunter/stashhunter/flight/FlightRoles.java`
- Modify: `src/main/java/com/stashhunter/stashhunter/utils/Config.java` (`cruiseMode` statt `useBaritonePathing`, Laden mit Migration, Speichern)
- Modify: `src/main/java/com/stashhunter/stashhunter/modules/StashHunterModule.java` (Setting `cruise-mode` statt `use-baritone-pathing`; Warnung ohne Baritone)
- Modify: `src/main/java/com/stashhunter/stashhunter/utils/ElytraController.java` (`useBaritone()` aufteilen)
- Test: `src/test/java/com/stashhunter/stashhunter/flight/FlightRolesTest.java`

**Interfaces:**
- Produces:
  - `enum CruiseMode { BARITONE, PITCH40, ELYTRAFLY }` (Meteor-Anzeige `baritone`, `pitch40`, `elytrafly`), `static CruiseMode migrate(String cruiseModeProperty, String useBaritonePathingProperty, boolean baritoneInstalled)`.
  - `FlightRoles` (alle `static boolean`, `ready` = `BaritoneBridge.isElytraPathingReady()`): `baritoneTravels(CruiseMode m, boolean ready)`, `baritoneTakesOff(CruiseMode m, boolean ready)`, `baritoneLands(CruiseMode m, boolean ready)`, `pitch40Travels(CruiseMode m)`, `managesBaritoneOptions(CruiseMode m, boolean ready)` — genau die Zuständigkeitstabelle der Spec.
  - `ElytraController`: `useBaritone()` entfällt; Reisen (`driveTowards`, `climbToAltitude`, `initiateFlight`-ElytraFly-Teil), Start (`restartBaritoneAfterLanding`, `elytraAutoJump`) und Landen (`handOffLandingToBaritone`, `landIfFireworksLow`) fragen je die passende `FlightRoles`-Methode. `isBaritoneFlight()` = `baritoneTravels`. Pitch40-Reisen kommt in Task 6; bis dahin verhält sich `PITCH40` beim Reisen wie `ELYTRAFLY`.

- [ ] **Step 1: Failing tests**

```java
@Test void tableBaritone()                          // BARITONE, ready: travels, takesOff, lands, manages
@Test void tablePitch40WithBaritone()               // PITCH40, ready: !travels, takesOff, lands, manages, pitch40Travels
@Test void tablePitch40WithoutBaritone()            // PITCH40, !ready: nichts von Baritone, pitch40Travels
@Test void tableElytraFlyWithBaritone()             // ELYTRAFLY, ready: !travels, !takesOff, lands, manages
@Test void baritoneModeWithoutBaritoneFallsBackToElytraFly() // BARITONE, !ready: alles false
@Test void migrateOldTrueAndFalse()                 // migrate(null, "true", x) == BARITONE; (null, "false", x) == ELYTRAFLY
@Test void newValueWinsOverOld()                    // migrate("PITCH40", "true", true) == PITCH40
@Test void defaultDependsOnBaritone()               // migrate(null, null, true) == BARITONE; (null, null, false) == ELYTRAFLY
@Test void garbageFallsBackToDefault()              // migrate("nope", null, false) == ELYTRAFLY
```
- [ ] **Step 2: Fehlschlag sehen** — Run: `./gradlew test --tests '*FlightRolesTest'` — Expected: FAIL
- [ ] **Step 3: `CruiseMode`, `FlightRoles` implementieren** — gleicher Befehl → PASS
- [ ] **Step 4: Config, Setting und `ElytraController` umstellen** (Setting-Beschreibung: „How the scan flight travels: baritone (Baritone's elytra pathing), pitch40 (glide with few rockets at high altitude), elytrafly (Meteor's ElytraFly).“)
- [ ] **Step 5: Build** — Run: `./gradlew build` — Expected: `BUILD SUCCESSFUL`, alle Tests grün; `git grep -n "useBaritonePathing" src/main` nur noch in der Migration in `Config`.
- [ ] **Step 6: Commit** — `git commit -m "Replace use-baritone-pathing with cruise-mode"`

### Task 2: Baritone-Optionen und geplante Landung

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/flight/OptionStore.java`
- Create: `src/main/java/com/stashhunter/stashhunter/flight/BaritoneOverrides.java`
- Create: `src/main/java/com/stashhunter/stashhunter/flight/PlannedLanding.java`
- Modify: `src/main/java/com/stashhunter/stashhunter/baritone/BaritoneBridge.java`, `BaritoneImpl.java` (`optionStore()`)
- Modify: `src/main/java/com/stashhunter/stashhunter/utils/ElytraController.java` (`initiateFlight`, `stop`, `restartBaritoneAfterLanding`)
- Modify: `src/main/java/com/stashhunter/stashhunter/modules/StashHunterModule.java` (Settings `manage-baritone-settings`, `baritone-firework-speed`; `GameLeftEvent`)
- Modify: `src/main/java/com/stashhunter/stashhunter/StashHunter.java` (Shutdown-Hook)
- Test: `src/test/java/com/stashhunter/stashhunter/flight/BaritoneOverridesTest.java`, `PlannedLandingTest.java`

**Interfaces:**
- Consumes: Task 1 (`FlightRoles.managesBaritoneOptions`).
- Produces:
  - `interface OptionStore { boolean has(String name); Object get(String name); void set(String name, Object value); }`
  - `BaritoneOverrides`: `static Map<String, Object> flightValues(double fireworkSpeed, int lowFireworkThreshold)` (die vier Werte aus den Global Constraints, Namen exakt `elytraConserveFireworks`, `elytraFireworkSpeed`, `elytraMinFireworksBeforeLanding`, `elytraAllowEmergencyLand`), `void apply(OptionStore store, Map<String, Object> values)` (sichert nur beim ersten `apply` seit dem letzten `restore`; unbekannte Namen übersprungen), `void restore(OptionStore store)`, `boolean applied()`.
  - `BaritoneBridge.optionStore()` → `OptionStore` über `BaritoneAPI.getSettings().byLowerName` (Name in Kleinbuchstaben), `null` ohne Baritone.
  - `PlannedLanding.isPlanned(boolean baritoneActive, boolean onGround, int rockets, int lowFireworkThreshold)` → `!baritoneActive && onGround && rockets <= lowFireworkThreshold + 2`.
  - Settings in `stash-hunter`: `manage-baritone-settings` (true, „Set Baritone's elytra options for the scan flight (save fireworks, landing threshold, emergency landing) and restore them afterwards.“), `baritone-firework-speed` (0.9, 0.5–1.5, sichtbar mit `manage-baritone-settings`).
  - `ElytraController`: `apply` in `initiateFlight` (Start, Resume, Neustart nach Landung), wenn `managesBaritoneOptions` und das Setting an; `restore` in `stop` und über `ElytraController.restoreBaritoneOptions()` aus `GameLeftEvent` und Shutdown-Hook. In `restartBaritoneAfterLanding` zuerst `PlannedLanding.isPlanned` → `pause()`, Chat `"Baritone landed with <n> rockets left - flight paused. Restock and use .stashhunter resume."`, Discord „Fireworks Low - Landed“, kein Neustart.

- [ ] **Step 1: Failing tests** (`OptionStore` als `HashMap`-Fake)

```java
@Test void applySetsValuesAndRestorePutsBackTheOriginals()
@Test void secondApplyKeepsTheUsersOriginals()     // apply, apply, restore → Originalwerte, nicht die eigenen
@Test void missingOptionIsSkipped()                // Store ohne elytraAllowEmergencyLand → übrige gesetzt/zurückgesetzt, keine Exception
@Test void restoreWithoutApplyChangesNothing()
@Test void landingThresholdIsTwoBelowTheMods()     // flightValues(0.9, 8).get("elytraMinFireworksBeforeLanding") == 6; threshold 2 → 1
@Test void baritoneLandingWithFewRocketsIsPlanned() // isPlanned(false, true, 10, 8) true; 11 → false; baritoneActive → false; airborne → false
```
- [ ] **Step 2: Fehlschlag sehen** — Run: `./gradlew test --tests '*BaritoneOverridesTest' --tests '*PlannedLandingTest'` — Expected: FAIL
- [ ] **Step 3: Implementieren** — gleicher Befehl → PASS
- [ ] **Step 4: Bridge, Settings und Einbindung**
- [ ] **Step 5: Build** — Run: `./gradlew build` — Expected: `BUILD SUCCESSFUL`
- [ ] **Step 6: Commit** — `git commit -m "Set Baritone's elytra options for the flight and restore them afterwards"`

### Task 3: Flug-Wächter (Logik)

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/flight/FlightPhase.java`
- Create: `src/main/java/com/stashhunter/stashhunter/flight/FlightSample.java`
- Create: `src/main/java/com/stashhunter/stashhunter/flight/FlightWatchdog.java`
- Test: `src/test/java/com/stashhunter/stashhunter/flight/FlightWatchdogTest.java`

**Interfaces:**
- Produces:
  - `enum FlightPhase { NONE, TRAVEL, LANDING, TAKEOFF, REPAIR }` mit `String label()` (`travelling`, `landing`, `taking off`, `repairing`) und `int deadlineTicks()` (Tabelle oben; `NONE` 0).
  - `record FlightSample(FlightPhase phase, long targetKey, double targetDistance, double y, boolean onGround, boolean fallFlying, String repairState)` — `targetKey` = `BlockPos.asLong` des aktuellen Ziels.
  - `enum WatchdogVerdict { OK, RETRY, GIVE_UP }`
  - `FlightWatchdog`: `FlightWatchdog(int maxRetries)`, `WatchdogVerdict tick(FlightSample s)` (ein Aufruf pro Tick), `void reset()`, `int retries()`, `FlightPhase phase()`. Phasenwechsel setzt Marke und Zähler zurück; Fortschritt (Tabelle) setzt die Marke und den Zähler zurück; Frist ohne Fortschritt → `RETRY` und neue Frist, beim `maxRetries + 1`-ten Mal `GIVE_UP`. `REPAIR` liefert nie `RETRY`, sondern nach der Frist direkt `GIVE_UP`. Nach `GIVE_UP` liefert der Wächter `OK`, bis `reset()` oder ein Phasenwechsel kommt.

- [ ] **Step 1: Failing tests** (Hilfe `run(watchdog, n, sampleFn)` zählt Verdicts)

```java
@Test void normalTravelNeverAlarms()               // 20 000 Ticks, Abstand sinkt 1 Block/Tick, alle 400 Ticks neues Ziel → nur OK
@Test void stuckTravelRetriesThenGivesUp()         // Abstand konstant: RETRY bei 600, 1200, 1800, GIVE_UP bei 2400
@Test void progressResetsTheCounter()              // 2 RETRY, dann Fortschritt, dann wieder 3 RETRY vor GIVE_UP
@Test void targetChangeCountsAsProgress()          // Abstand konstant, Ziel wechselt bei Tick 590 → kein RETRY bei 600
@Test void stuckTakeoffGivesUp()                   // TAKEOFF, am Boden, nie fallFlying → RETRY ×3, GIVE_UP
@Test void takeoffNeedsHeightNotJustGliding()      // fallFlying, aber nur +3 Blöcke → zählt nicht als Fortschritt
@Test void stuckLandingGivesUp()                   // LANDING, y konstant in der Luft → GIVE_UP nach 4 Fristen
@Test void landingOnGroundIsProgress()
@Test void longRepairWithinDeadlineIsFine()        // REPAIR, Zustand wechselt alle 5000 Ticks → nur OK
@Test void stuckRepairGivesUpWithoutRetry()        // REPAIR, gleicher Zustand 6000 Ticks → GIVE_UP, nie RETRY
@Test void phaseChangeResetsRetries()
@Test void quietAfterGivingUp()                    // nach GIVE_UP gleiche Phase weiter → OK
```
- [ ] **Step 2: Fehlschlag sehen** — Run: `./gradlew test --tests '*FlightWatchdogTest'` — Expected: FAIL
- [ ] **Step 3: Implementieren**
- [ ] **Step 4: Grün** — gleicher Befehl — Expected: PASS
- [ ] **Step 5: Commit** — `git commit -m "Add a flight watchdog for stalled phases"`

### Task 4: Gemeinsamer sicherer Sinkflug

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/utils/SafeDescent.java`
- Modify: `src/main/java/com/stashhunter/stashhunter/modules/AutoElytraRepair.java` (`borrowElytraFly`, `handleLanding`-Sinkteil, `safeGroundY`, `landsBeforeElytraFails`, `restoreElytraFly`, Tasten)

**Interfaces:**
- Produces:
  - `SafeDescent` (eine Instanz pro Nutzer): `boolean start()` (ElytraFly ausleihen: Vanilla, Autopilot aus, Auto-Takeoff an, einschalten; `false` ohne ElytraFly), `enum Status { DESCENDING, LANDED, FAILED }`, `Status tick()` (Elytra öffnen, über sicherem Boden Sneak, sonst Vorwärts; `LANDED` am Boden; `FAILED` nach 120 s oder wenn die Elytra vor dem Boden versagt), `String failure()`, `void stop()` (Tasten los, ElytraFly-Einstellungen und Ein/Aus-Zustand zurück).
  - `AutoElytraRepair` nutzt `SafeDescent` für LANDING; sein Verhalten bleibt gleich (Meldungen, Timeout, Not-Disconnect bei kritischer Elytra, `landOnly`).

Kein Unit-Test möglich (ElytraFly, Level). Verschieben, nicht ändern.

- [ ] **Step 1: `SafeDescent` herauslösen, `AutoElytraRepair` umstellen**
- [ ] **Step 2: Build** — Run: `./gradlew build` — Expected: `BUILD SUCCESSFUL`, alle Tests grün
- [ ] **Step 3: Commit** — `git commit -m "Extract the safe descent from auto-elytra-repair"`

### Task 5: Wächter einbinden und sicher aufgeben

**Files:**
- Modify: `src/main/java/com/stashhunter/stashhunter/utils/ElytraController.java` (`onTick`: Sample bauen, Verdict ausführen; Rettungslandung; `landingAfterCompletion`-Timeout)
- Modify: `src/main/java/com/stashhunter/stashhunter/modules/StashHunterModule.java` (Setting `watchdog-retries`)
- Modify: `src/main/java/com/stashhunter/stashhunter/modules/AutoElytraRepair.java` (`getCurrentStateName` für das Sample, `abortRepair` von außen: `stopStuckRepair()`)

**Interfaces:**
- Consumes: Tasks 1–4.
- Produces:
  - Setting `watchdog-retries` (3, 1–10): „How often the flight watchdog retries a stalled phase before it lands safely and pauses.“
  - Phase je Tick: Reparatur läuft → `REPAIR`; `landingAfterCompletion` oder Rettungslandung → `LANDING`; Flug aktiv und am Boden (nicht pausiert) → `TAKEOFF`; Flug aktiv in der Luft → `TRAVEL`; sonst `NONE`.
  - `RETRY`: `TRAVEL`/`TAKEOFF` → `baritoneTargetPos = null` (Pfad neu) bzw. mit ElytraFly `deployElytra()`; `LANDING` mit Baritone → Landepfad neu setzen.
  - `GIVE_UP`, Meldung aus den Global Constraints (Discord mit Waypoint `n/m` und Position):
    - am Boden: `pause()`.
    - `TRAVEL` in der Luft: Trip speichern; `baritoneLands` → `landSafely()`, sonst `SafeDescent`; am Boden `pause()` (Trip ist schon gespeichert).
    - `LANDING` (Baritone-Landung hängt, ersetzt „Landing timed out - staying airborne“): `BaritoneBridge.cancel()`, `SafeDescent` bis zum Boden.
    - nach Scan-Ende (`justCompleted`): gleiche Landung, danach nur Meldung.
    - `REPAIR`: `AutoElytraRepair.stopStuckRepair()` (Flug bleibt pausiert).
  - Während einer Rettungslandung schweigen `AltitudeLossDetector` und `auto-firework` (über `ElytraController.isLandingAfterCompletion()` bzw. neues `isRescueLanding()`).

Kein Unit-Test möglich (Glue). Prüfung über Build und In-game-Checkliste (Task 10).

- [ ] **Step 1: Setting und Sample**
- [ ] **Step 2: Verdicts ausführen, Rettungslandung mit `SafeDescent`**
- [ ] **Step 3: Build** — Run: `./gradlew build` — Expected: `BUILD SUCCESSFUL`
- [ ] **Step 4: Commit** — `git commit -m "Watch every flight phase and land safely before pausing"`

### Task 6: Pitch40

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/flight/Pitch40Controller.java`
- Create: `src/main/java/com/stashhunter/stashhunter/utils/FireworkUse.java`
- Modify: `src/main/java/com/stashhunter/stashhunter/modules/AutoFirework.java` (Raketen-Nutzung über `FireworkUse`)
- Modify: `src/main/java/com/stashhunter/stashhunter/utils/ElytraController.java` (Reisen mit `PITCH40`; Übergabe nach Baritone-Start)
- Modify: `src/main/java/com/stashhunter/stashhunter/modules/StashHunterModule.java` (Settings `pitch40-altitude`, `pitch40-min-altitude`, sichtbar bei `cruise-mode` `pitch40`)
- Test: `src/test/java/com/stashhunter/stashhunter/flight/Pitch40ControllerTest.java`

**Interfaces:**
- Consumes: Task 1.
- Produces:
  - `Pitch40Controller`: `enum State { CLIMB, DIVE, RISE }` (CLIMB = mit Raketen auf `pitch40-altitude`; DIVE = Sinken zum Beschleunigen; RISE = Steigen mit −40°), `record Command(State next, float pitch, boolean fireRocket)`, `static Command decide(State state, double y, double speedBps, int altitude, int minAltitude, int ticksSinceRocket)`, `static float yawTowards(double fromX, double fromZ, double toX, double toZ)`.
    - CLIMB: Pitch −40, Rakete wenn `ticksSinceRocket >= 40`; ab `y >= altitude` → DIVE.
    - DIVE: Pitch +35; ab `speedBps >= 32` → RISE.
    - RISE: Pitch −40; unter `speedBps < 12` → DIVE.
    - In DIVE/RISE: `y < minAltitude` → CLIMB (nur dort wird gezündet).
  - `FireworkUse`: `static boolean useRocket()` (Rakete ohne Sterne aus Hotbar/Offhand, Slot tauschen, benutzen, zurücktauschen; `false` ohne Rakete), `static boolean isSafeRocket(ItemStack stack)`.
  - `ElytraController`: `pitch40Travels` → Steuerung per `decide` + `yawTowards` (Waypoint), Rakete per `FireworkUse`; Start mit Baritone (`baritoneTakesOff`) bis `isFallFlying` und 10 Blöcke über der Start-Höhe, dann `BaritoneBridge.cancel()` und CLIMB; ohne Baritone ElytraFly-Auto-Takeoff wie heute, danach CLIMB. `landIfFireworksLow` prüft künftig bei `baritoneTravels || pitch40Travels` (beide brauchen Raketen); in Pitch40 ohne Baritone landet es mit `SafeDescent` (Task 4) und pausiert am Boden, mit Baritone über `landSafely()`. `isPitch40Active()` für `auto-firework`.

- [ ] **Step 1: Failing tests**

```java
@Test void climbsWithRocketsUntilAltitude()     // CLIMB, y 200 → pitch -40, fireRocket (ticksSinceRocket 40); y 320 → DIVE
@Test void rocketSpacingInClimb()               // CLIMB, ticksSinceRocket 10 → fireRocket false
@Test void diveUntilFastThenRise()              // DIVE 31 B/s → DIVE; 32 → RISE
@Test void riseUntilSlowThenDive()              // RISE 12 → RISE; 11.9 → DIVE
@Test void neverFiresWhileGlidingAboveMinimum()  // DIVE/RISE bei y 250..320, beliebige Tempi → fireRocket nie
@Test void dropsBelowMinimumClimbAgain()        // RISE, y 239 → CLIMB
@Test void yawPointsAtTheWaypoint()             // von 0,0 nach 0,100 → 0°; nach 100,0 → -90°
```
- [ ] **Step 2: Fehlschlag sehen** — Run: `./gradlew test --tests '*Pitch40ControllerTest'` — Expected: FAIL
- [ ] **Step 3: `Pitch40Controller` implementieren** — gleicher Befehl → PASS
- [ ] **Step 4: `FireworkUse` herausziehen, Settings, Einbindung in `ElytraController`**
- [ ] **Step 5: Build** — Run: `./gradlew build` — Expected: `BUILD SUCCESSFUL`
- [ ] **Step 6: Commit** — `git commit -m "Add pitch40 as a cruise mode"`

### Task 7: `auto-firework` nur bei Tempo- und Höhenverlust

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/utils/AltitudeTrend.java`
- Modify: `src/main/java/com/stashhunter/stashhunter/utils/FireworkBoost.java` (`shouldBoost`)
- Modify: `src/main/java/com/stashhunter/stashhunter/modules/AutoFirework.java` (Setting `min-altitude-loss`, Pause bei Pitch40/Rettungslandung, Beschreibung)
- Test: `src/test/java/com/stashhunter/stashhunter/utils/AltitudeTrendTest.java`, `FireworkBoostTest.java`

**Interfaces:**
- Produces:
  - `AltitudeTrend`: `AltitudeTrend(int windowTicks)`, `void add(double y)` (ein Wert pro Tick), `double loss()` (Höhe vor `windowTicks` minus jetzt; 0, solange das Fenster nicht voll ist), `void clear()`.
  - `FireworkBoost.shouldBoost(boolean fallFlying, double forwardSpeedBps, double minSpeedBps, double altitudeLoss, double minAltitudeLoss, int ticksSinceUse, int useDelay)` — zusätzlich `altitudeLoss >= minAltitudeLoss`.
  - Setting `min-altitude-loss` (4.0, 0–20): „Only fire when you also lost at least this many blocks of height in the last 2 seconds.“ `AltitudeTrend` jeden Tick füttern (auch zwischen den Checks), beim Aktivieren und bei Dimensionswechsel leeren.

- [ ] **Step 1: Failing tests**

```java
@Test void lossNeedsAFullWindow()             // 39 Werte → loss 0
@Test void lossIsHeightDifferenceOverWindow()  // 40 Werte von 200 auf 190 → 10
@Test void climbingIsNoLoss()                  // steigend → loss <= 0
@Test void slowButLevelFlightDoesNotBoost()   // speed 15 < 20, loss 1 < 4 → false
@Test void slowAndSinkingBoosts()             // speed 15, loss 5 → true
```
Bestehende `FireworkBoostTest`-Fälle auf die neue Signatur umstellen (`altitudeLoss` = `minAltitudeLoss` = 0 behält ihr Verhalten).
- [ ] **Step 2: Fehlschlag sehen** — Run: `./gradlew test --tests '*AltitudeTrendTest' --tests '*FireworkBoostTest'` — Expected: FAIL
- [ ] **Step 3: Implementieren, `AutoFirework` umstellen** — gleicher Befehl → PASS
- [ ] **Step 4: Build** — Run: `./gradlew build` — Expected: `BUILD SUCCESSFUL`
- [ ] **Step 5: Commit** — `git commit -m "Fire rockets only when speed and height drop"`

### Task 8: `sign-logger` und `.sh signs`

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/utils/SignLog.java`
- Create: `src/main/java/com/stashhunter/stashhunter/modules/SignLogger.java`
- Modify: `src/main/java/com/stashhunter/stashhunter/signals/SignText.java` (`lines`, `hasText` darauf)
- Modify: `src/main/java/com/stashhunter/stashhunter/commands/StashHunterCommand.java` (`signs`, Hilfe-Text)
- Modify: `src/main/java/com/stashhunter/stashhunter/StashHunter.java` (Modul registrieren)
- Test: `src/test/java/com/stashhunter/stashhunter/utils/SignLogTest.java`

**Interfaces:**
- Consumes: `AppendFiles`, `ServerKey`.
- Produces:
  - `SignText.lines(SignBlockEntity sign)` → `record Lines(List<String> front, List<String> back)` (leere Zeilen weggelassen); `hasText` = eine der Listen nicht leer.
  - `SignLog`: `record SignRecord(String time, String dimension, int x, int y, int z, String front, String back)`, `static SignLog load(Path file)`, `boolean add(SignRecord record)` (`false`, wenn Dimension + Position schon bekannt; sonst anhängen), `List<SignRecord> search(String text, int limit)` (ohne Groß/Klein in vorn oder hinten, neueste zuerst; leerer Text = neueste), `int size()`. Zeilenformat: `time<TAB>dimension<TAB>x<TAB>y<TAB>z<TAB>front<TAB>back`, Zeilen eines Schilds mit ` / ` verbunden, Tabs und Zeilenumbrüche im Text durch Leerzeichen ersetzt.
  - `sign-logger`: beim Aktivieren alle geladenen Chunks, danach `ChunkDataEvent` und `BlockUpdateEvent` (Schild) — Schild-Block-Entities mit Text → `SignLog.add`; Datei pro Server, beim Serverwechsel neu laden. Setting `chat-feedback` (aus): neue Schilder im Chat.
  - `.sh signs [text]`: bis zu 10 Treffer `"<x, y, z> (<dimension>): <front> | <back>"`, sonst `"No signs found."`; ohne Text die 10 neuesten und die Anzahl.

- [ ] **Step 1: Failing tests** (`@TempDir`)

```java
@Test void eachSignIsLoggedOnce()             // add zweimal gleiche Position → zweites false, Datei 1 Zeile
@Test void knownSignsSurviveReload()          // add, neu laden, add gleiche Position → false
@Test void searchIgnoresCaseAndChecksBothSides() // "BASE" findet back "my base"
@Test void tabsAndNewlinesAreFlattened()      // front "a\tb" → Datei-Zeile hat 7 Felder
@Test void emptySearchListsNewestFirst()
@Test void sameCoordinatesInOtherDimensionAreNew()
```
- [ ] **Step 2: Fehlschlag sehen** — Run: `./gradlew test --tests '*SignLogTest'` — Expected: FAIL
- [ ] **Step 3: `SignLog` implementieren** — gleicher Befehl → PASS
- [ ] **Step 4: `SignText.lines`, Modul und Befehl**
- [ ] **Step 5: Build** — Run: `./gradlew build` — Expected: `BUILD SUCCESSFUL`
- [ ] **Step 6: Commit** — `git commit -m "Add sign-logger and .sh signs"`

### Task 9: `auto-portal`

**Files:**
- Create: `src/main/java/com/stashhunter/stashhunter/utils/PortalPlan.java`
- Create: `src/main/java/com/stashhunter/stashhunter/modules/AutoPortal.java`
- Modify: `src/main/java/com/stashhunter/stashhunter/StashHunter.java` (Modul registrieren)
- Test: `src/test/java/com/stashhunter/stashhunter/utils/PortalPlanTest.java`

**Interfaces:**
- Produces:
  - `PortalPlan`: `interface Grid { boolean solid(int x, int y, int z); boolean replaceable(int x, int y, int z); }`, `record Plan(List<BlockPos> obsidian, BlockPos ignite, BlockPos inside)`, `static Optional<Plan> find(Grid grid, BlockPos feet, Direction facing)` — Rahmen 2 Blöcke vor dem Spieler, quer zur Blickrichtung: alle 14 Rahmenplätze und das 2 × 3-Innere `replaceable`, die 4 Blöcke unter der unteren Reihe `solid`, kein Rahmenplatz in Füßen/Kopf des Spielers. `obsidian` in Setzreihenfolge: untere Reihe mit Ecken, Seitensäulen von unten, obere Reihe von den Ecken nach innen (jeder Block hat beim Setzen einen gesetzten oder festen Nachbarn). `ignite` = innerer Block über der unteren Reihe, `inside` = Zielblock zum Hineinlaufen.
  - `auto-portal`: beim Aktivieren prüfen (14 Obsidian, Feuerzeug, `find`), sonst Meldung `"Need 14 obsidian"` / `"Need flint and steel"` / `"No room for a portal in front of you"` und aus. Setzt mit `place-delay` (Default 4 Ticks, 1–20), zündet, läuft hinein (Vorwärtstaste über `KeyHold`, höchstens 100 Ticks), schaltet sich danach aus. Hotbar nach jedem Setzen wiederherstellen.
  - Herkunft: zuerst PathSeekers `AutoPortal` ansehen (github.com/FaxHack/PathSeeker, Dateikopf). Steht dort keine fremde Herkunft, darf portiert werden (Attribution im Klassenkopf, Lizenz Apache-2.0); sonst clean-room. Das Ergebnis der Prüfung kommt in den Klassenkopf und den Commit. `PortalPlan` und seine Tests gelten in beiden Fällen.

- [ ] **Step 1: Failing tests** (Grid als Set fester Blöcke, Rest `replaceable`)

```java
@Test void flatGroundGivesAFourteenBlockFrame()   // Plan.obsidian().size() == 14, Rahmen senkrecht zu facing
@Test void everyBlockHasASupportWhenPlaced()      // für jeden Index: Nachbar fest oder früher in der Liste
@Test void gapInTheGroundIsNoRoom()               // ein Block unter der unteren Reihe fehlt → empty
@Test void wallInTheWayIsNoRoom()                 // ein Innenblock solid → empty
@Test void frameNeverOverlapsThePlayer()
@Test void ignitePointIsInsideAboveTheBottomRow()
```
- [ ] **Step 2: Fehlschlag sehen** — Run: `./gradlew test --tests '*PortalPlanTest'` — Expected: FAIL
- [ ] **Step 3: `PortalPlan` implementieren** — gleicher Befehl → PASS
- [ ] **Step 4: Herkunft prüfen, Modul bauen**
- [ ] **Step 5: Build** — Run: `./gradlew build` — Expected: `BUILD SUCCESSFUL`
- [ ] **Step 6: Commit** — `git commit -m "Add auto-portal"`

### Task 10: Doku und In-game-Checkliste

**Files:**
- Modify: `README.md` (*How it works* → Flug/Wächter/Pitch40; *Modules and settings* → `cruise-mode`, `manage-baritone-settings`, `baritone-firework-speed`, `watchdog-retries`, `pitch40-*`, `auto-firework` `min-altitude-loss`, `sign-logger`, `auto-portal`; *Commands* → `.sh signs`; *Files it creates* → `signs/`)
- Modify: `CHANGELOG.md` (`[Unreleased]`: *Added*, *Changed* — `use-baritone-pathing` → `cruise-mode`, `auto-firework`; *Fixed* — Hänger ohne Meldung)
- Modify: `PLAN.md` (Abschnitt 1: Checkliste „Flug & Komfort“; Abschnitt 3: 64, 65, 66 erledigt, 61 und Highlight Old Lava gestrichen, ElytraSwap = `swap-to-spare`)

- [ ] **Step 1: README und CHANGELOG** nach den tatsächlichen Namen.
- [ ] **Step 2: PLAN.md-Checkliste:** Raketenverbrauch pro 20 Minuten Streifenflug vorher (26.2.2-Werte notieren) und nachher je `cruise-mode`; Baritone-Optionen (`#elytraConserveFireworks` usw.) nach Stop, Pause, Abschluss, Disconnect und Spielende wieder wie vorher, mit `manage-baritone-settings` aus unverändert; Start nach Landung auf flachem Boden klappt; absichtlich blockierter Start (Spieler eingemauert) → nach den Versuchen „Flight stuck while taking off - paused“ mit Discord; hängende Baritone-Landung (Landeplatz unmöglich, z. B. über Ozean) → sicherer Sinkflug statt „staying airborne“; Baritone-Notlandung mit wenigen Raketen → Pause ohne Neustart; Pitch40 mit und ohne Baritone: Steigen auf 320, Gleiten ohne Raketen bis 240, Zünden erst darunter, Landen bei Raketen knapp; `auto-firework` im normalen Gleitflug deutlich seltener; alte Config mit `use-baritone-pathing` aus → `cruise-mode` `elytrafly`; `sign-logger` schreibt jedes Schild einmal, `.sh signs base` findet es; `auto-portal` baut, zündet und läuft hinein, meldet fehlendes Obsidian/Feuerzeug/Platz.
- [ ] **Step 3: Prüfen** — Run: `git grep -n "cruise-mode\|sign-logger\|auto-portal\|\.sh signs" README.md` — Expected: Treffer in Settings-, Modul- und Command-Tabelle.
- [ ] **Step 4: Commit** — `git commit -m "Document flight comfort, sign-logger and auto-portal"`
