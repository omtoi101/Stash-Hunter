package com.stashhunter.stashhunter.commands;

import com.stashhunter.stashhunter.modules.StashHunterModule;
import com.stashhunter.stashhunter.modules.AutoElytraRepair;
import com.stashhunter.stashhunter.modules.StorageLooter;
import com.stashhunter.stashhunter.structures.ResolvedSeed;
import com.stashhunter.stashhunter.structures.SeedService;
import com.stashhunter.stashhunter.utils.Config;
import com.stashhunter.stashhunter.utils.ElytraController;
import com.stashhunter.stashhunter.utils.GridWaypoints;
import com.stashhunter.stashhunter.utils.SlimeChunks;
import com.stashhunter.stashhunter.utils.SpiralWaypoints;
import com.stashhunter.stashhunter.utils.TripHistory;
import com.stashhunter.stashhunter.utils.TripManager;
import com.stashhunter.stashhunter.utils.TripManager.TripData;
import com.stashhunter.stashhunter.utils.WaypointPath;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Modules;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import meteordevelopment.meteorclient.commands.Command;
import meteordevelopment.meteorclient.MeteorClient;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.world.phys.Vec3;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

public class StashHunterCommand extends Command {
    private static final DateTimeFormatter SAVED_AT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
        .withZone(ZoneId.systemDefault());

    public StashHunterCommand() {
        super("stashhunter", "Controls the stash finding flight system.", "sh");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        // Start scanning with coordinates and optional strip width using a greedy string
        builder.then(literal("start")
            .then(argument("args", StringArgumentType.greedyString())
                .executes(context -> {
                    String[] parts = StringArgumentType.getString(context, "args").split(" ");

                    // 1. Validate the number of arguments provided
                    if (parts.length < 4 || parts.length > 5) {
                        error("Invalid arguments. Usage: start <x1> <z1> <x2> <z2> [stripWidth]");
                        return SINGLE_SUCCESS;
                    }

                    try {
                        // 2. Parse coordinates from the parts
                        int x1 = parseCoordinate(parts[0], true);
                        int z1 = parseCoordinate(parts[1], false);
                        int x2 = parseCoordinate(parts[2], true);
                        int z2 = parseCoordinate(parts[3], false);

                        // 3. Parse optional stripWidth, using default if not present
                        int stripWidth = 128; // Default value
                        if (parts.length == 5) {
                            stripWidth = Integer.parseInt(parts[4]);
                            // You can add validation for the stripWidth range here if you want
                            if (stripWidth < 50 || stripWidth > 500) {
                                error("Strip width must be between 50 and 500.");
                                return SINGLE_SUCCESS;
                            }
                        }

                        return startScanning(x1, z1, x2, z2, stripWidth);

                    } catch (NumberFormatException e) {
                        error("Invalid coordinate or stripWidth format. Use numbers, ~, or ~<offset>.");
                        return SINGLE_SUCCESS;
                    }
                })
            )
        );

        // Spiral outward from a center: nearest ground first, for searching around spawn or a portal
        builder.then(literal("spiral")
            .then(argument("args", StringArgumentType.greedyString())
                .executes(context -> {
                    String[] parts = StringArgumentType.getString(context, "args").trim().split("\\s+");

                    // 1-2 args: centered on the player; 3-4 args: explicit center first
                    if (parts.length < 1 || parts.length > 4) {
                        error("Invalid arguments. Usage: spiral [<x> <z>] <radius> [gap]");
                        return SINGLE_SUCCESS;
                    }

                    try {
                        boolean explicitCenter = parts.length >= 3;
                        int centerX = parseCoordinate(explicitCenter ? parts[0] : "~", true);
                        int centerZ = parseCoordinate(explicitCenter ? parts[1] : "~", false);
                        int offset = explicitCenter ? 2 : 0;
                        int radius = Integer.parseInt(parts[offset]);

                        // Neighbouring rings' scans just meet; 128 with the default scan-radius of 64.
                        int gap = Math.clamp(2L * Config.scanRadius, 50, 500);
                        if (parts.length > offset + 1) {
                            gap = Integer.parseInt(parts[offset + 1]);
                            if (gap < 50 || gap > 500) {
                                error("Gap must be between 50 and 500.");
                                return SINGLE_SUCCESS;
                            }
                        }

                        return startSpiral(centerX, centerZ, radius, gap);

                    } catch (NumberFormatException e) {
                        error("Invalid coordinate, radius or gap format. Use numbers, ~, or ~<offset>.");
                        return SINGLE_SUCCESS;
                    }
                })
            )
        );

        // Stop scanning
        builder.then(literal("stop")
            .executes(context -> {
                // A post-completion Baritone landing runs with active=false; stop must still cancel it.
                if (ElytraController.isActive() || ElytraController.isLandingAfterCompletion()) {
                    ElytraController.stop();
                    info("Stash hunter flight stopped.");
                } else if (keepPausedAfterRepair()) {
                    info("Elytra repair in progress - it finishes, then the flight stays stopped.");
                } else {
                    error("Stash hunter is not currently active.");
                }
                return SINGLE_SUCCESS;
            })
        );

        // Pause scanning
        builder.then(literal("pause")
            .executes(context -> {
                if (ElytraController.isActive()) {
                    ElytraController.pause();
                    info("Stash hunter flight paused.");
                } else if (keepPausedAfterRepair()) {
                    info("Elytra repair in progress - the flight is saved and stays paused afterwards.");
                } else {
                    error("Stash hunter is not currently active.");
                }
                return SINGLE_SUCCESS;
            })
        );

        // Resume scanning: the latest trip, or one given by name or timestamp
        builder.then(literal("resume")
            .executes(context -> resumeTrip(TripManager.getLatestTrip(), "No saved trip to resume."))
            .then(argument("trip", StringArgumentType.greedyString())
                .suggests((context, suggestions) -> SharedSuggestionProvider.suggest(tripNames(), suggestions))
                .executes(context -> {
                    String key = StringArgumentType.getString(context, "trip");
                    return resumeTrip(TripManager.findTrip(key), "No saved trip called \"" + key.trim() + "\" (see .stashhunter list).");
                })
            )
        );

        // Name the running flight's trip (or the latest one), so it can be resumed by name and isn't dropped
        builder.then(literal("name")
            .then(argument("name", StringArgumentType.greedyString())
                .executes(context -> {
                    TripData trip = runningOrLatestTrip();
                    if (trip == null) {
                        error("No saved trip to name. Start a flight first.");
                        return SINGLE_SUCCESS;
                    }
                    String name = StringArgumentType.getString(context, "name").trim();
                    String problem = TripManager.renameTrip(trip.timestamp, name);
                    if (problem != null) error("%s", problem);
                    else info("Trip %d is now called \"%s\". Resume it with .stashhunter resume %s", trip.timestamp, name, name);
                    return SINGLE_SUCCESS;
                })
            )
        );

        // Delete a saved trip (named trips are only removed this way)
        builder.then(literal("delete")
            .then(argument("trip", StringArgumentType.greedyString())
                .suggests((context, suggestions) -> SharedSuggestionProvider.suggest(tripNames(), suggestions))
                .executes(context -> {
                    String key = StringArgumentType.getString(context, "trip");
                    TripData trip = TripManager.findTrip(key);
                    if (trip == null) {
                        error("No saved trip called \"%s\" (see .stashhunter list).", key.trim());
                    } else if (ElytraController.isActive() && trip.timestamp == ElytraController.getTripTimestamp()) {
                        error("That is the running flight. Stop it first (.stashhunter stop).");
                    } else {
                        TripManager.deleteTrip(trip.timestamp);
                        info("Deleted trip %s.", describe(trip));
                    }
                    return SINGLE_SUCCESS;
                })
            )
        );

        // List trips
        builder.then(literal("list")
            .executes(context -> {
                List<TripData> trips = TripManager.getTrips();
                if (trips.isEmpty()) {
                    info("No saved trips.");
                    return SINGLE_SUCCESS;
                }
                info("Saved trips (newest first):");
                for (TripData trip : trips) {
                    String progress = TripHistory.isComplete(trip) ? "complete"
                        : String.format(Locale.ROOT, "waypoint %d/%d, %d%%", trip.currentWaypoint + 1, trip.waypoints.size(),
                            Math.round(100 * TripHistory.progress(trip)));
                    info("  §f%s §7- %s, %s km, saved %s", describe(trip), progress, km(WaypointPath.length(trip.waypoints)),
                        SAVED_AT.format(Instant.ofEpochMilli(trip.timestamp)));
                }
                return SINGLE_SUCCESS;
            })
        );

        // Status command
        builder.then(literal("status")
            .executes(context -> {
                String status = ElytraController.getStatus();
                info("Stash-Hunter Status: " + status);

                if (ElytraController.isActive()) {
                    info("Current waypoint: " + (ElytraController.getCurrentWaypoint() + 1) +
                        "/" + ElytraController.getTotalWaypoints());
                    // By distance: a spiral's later legs are much longer, so the waypoint count runs ahead.
                    double length = ElytraController.getPathLength();
                    if (length > 0) {
                        double flown = ElytraController.getDistanceFlown();
                        info("Progress: %d%% (%s of %s km)", Math.round(100 * flown / length), km(flown), km(length));
                    }

                    if (ElytraController.getCurrentTarget() != null) {
                        var target = ElytraController.getCurrentTarget();
                        info("Current target: " + (int)target.x + ", " + (int)target.z);
                    }
                }
                return SINGLE_SUCCESS;
            })
        );

        // Scan diagnostics: the running period (flight, or since enabling) and the session total
        builder.then(literal("diag")
            .executes(context -> {
                StashHunterModule module = Modules.get().get(StashHunterModule.class);
                if (module == null) {
                    error("Stash-Hunter module not found.");
                    return SINGLE_SUCCESS;
                }
                for (String line : module.diagnosticsLines()) info(line);
                return SINGLE_SUCCESS;
            })
        );

        // Flight altitude command
        builder.then(literal("altitude")
            .executes(context -> {
                info("Flight altitude: §fY=" + Config.flightAltitude + " §7(100-400)");
                return SINGLE_SUCCESS;
            })
            .then(argument("y", IntegerArgumentType.integer(100, 400))
                .executes(context -> {
                    StashHunterModule module = Modules.get().get(StashHunterModule.class);
                    if (module == null) {
                        error("Stash-Hunter module not found.");
                        return SINGLE_SUCCESS;
                    }
                    int altitude = module.setFlightAltitude(IntegerArgumentType.getInteger(context, "y"));
                    info("Flight altitude set to §fY=" + altitude + (ElytraController.isActive() ? " §7- the current flight follows." : "."));
                    return SINGLE_SUCCESS;
                })
            )
        );

        // World seed of this server, for the structure locator and slime-chunks. Only "show" prints it.
        builder.then(literal("seed")
            .executes(context -> seedStatus())
            .then(literal("show")
                .executes(context -> {
                    Optional<ResolvedSeed> seed = SeedService.resolved();
                    if (seed.isEmpty()) error("No world seed - use .sh seed <seed>");
                    else info("World seed: %d (%s)", seed.get().seed(), seed.get().source().label());
                    return SINGLE_SUCCESS;
                })
            )
            .then(literal("clear")
                .executes(context -> {
                    String server = SeedService.serverName();
                    if (server == null) {
                        error("Join a world first.");
                        return SINGLE_SUCCESS;
                    }
                    SeedService.clear();
                    info("World seed cleared for %s.", server);
                    return SINGLE_SUCCESS;
                })
            )
            .then(argument("seed", StringArgumentType.word())
                .executes(context -> {
                    String server = SeedService.serverName();
                    if (server == null) {
                        error("Join a world first.");
                        return SINGLE_SUCCESS;
                    }
                    OptionalLong seed = SlimeChunks.parseSeed(StringArgumentType.getString(context, "seed"));
                    if (seed.isEmpty()) {
                        error("No world seed - use .sh seed <seed>");
                        return SINGLE_SUCCESS;
                    }
                    SeedService.setManual(seed.getAsLong());
                    info("World seed set for %s.", server);
                    return SINGLE_SUCCESS;
                })
            )
        );

        // Loot the nearest found stash with storage-looter, or resume a paused run
        builder.then(literal("loot")
            .executes(context -> {
                StorageLooter looter = Modules.get().get(StorageLooter.class);
                if (looter == null) {
                    error("Storage looter module not found.");
                } else if (!looter.isActive()) {
                    looter.toggle(); // onActivate starts or resumes
                } else {
                    looter.startOrResume();
                }
                return SINGLE_SUCCESS;
            })
        );

        // Help command
        builder.then(literal("help")
            .executes(context -> {
                info("Stash-Hunter Commands:");
                info("§7.stashhunter start <x1> <z1> <x2> <z2> [stripWidth] §f- Start scanning an area");
                info("§7.stashhunter spiral [<x> <z>] <radius> [gap] §f- Scan in a square spiral (centered on you without x/z)");
                info("§7.stashhunter stop §f- Stop the current scanning operation");
                info("§7.stashhunter pause §f- Pause the current scanning operation");
                info("§7.stashhunter resume [name|timestamp] §f- Resume the latest or a specific trip");
                info("§7.stashhunter name <name> §f- Name the current (or latest) trip; named trips are kept until deleted");
                info("§7.stashhunter delete <name|timestamp> §f- Delete a saved trip");
                info("§7.stashhunter list §f- List all saved trips with their progress");
                info("§7.stashhunter status §f- Show current status and progress");
                info("§7.stashhunter altitude [y] §f- Show or set the flight altitude (100-400, applies to the current flight)");
                info("§7.stashhunter diag §f- Show scan diagnostics: chunks, signals, rejected candidates, hints and stashes");
                info("§7.stashhunter seed [<seed>|show|clear] §f- Show, set or clear this server's world seed (structure filter, slime-chunks)");
                info("§7.stashhunter loot §f- Loot the nearest found stash into shulker boxes and your ender chest, or resume a paused run");
                info("§7.stashhunter repair §f- Show elytra repair status");
                info("§7.stashhunter repair toggle §f- Toggle auto elytra repair");
                info("§7.stashhunter help §f- Show this help message");
                info("");
                info("§eCoordinate Examples:");
                info("§f.stashhunter start 1000 1000 5000 5000 150 §7- Absolute coordinates");
                info("§f.stashhunter start ~ ~ ~4000 ~4000 150 §7- Relative to current position");
                info("§f.stashhunter start ~-2000 ~-2000 ~2000 ~2000 120 §7- Relative with offsets");
                info("§f.stashhunter spiral 3000 §7- Spiral out to 3000 blocks around you");
                info("");
                info("§7Use §f~§7 for relative coordinates (current position)");
                info("§7Use §f~<number>§7 for relative coordinates with offset");
                return SINGLE_SUCCESS;
            })
        );

        // Repair status command
        builder.then(literal("repair")
            .executes(context -> {
                AutoElytraRepair repairModule = Modules.get().get(AutoElytraRepair.class);
                if (repairModule == null) {
                    error("Auto Elytra Repair module not found.");
                    return SINGLE_SUCCESS;
                }

                if (!repairModule.isActive()) {
                    info("Auto Elytra Repair: §cDisabled");
                } else if (repairModule.isRepairing()) {
                    info("Auto Elytra Repair: §eActive - " + repairModule.getCurrentStateName());
                } else {
                    info("Auto Elytra Repair: §aEnabled - Monitoring");
                }

                // Show current elytra status
                if (MeteorClient.mc.player != null) {
                    net.minecraft.world.item.ItemStack chestSlot = MeteorClient.mc.player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
                    if (chestSlot.getItem() == net.minecraft.world.item.Items.ELYTRA) {
                        int durability = chestSlot.getMaxDamage() - chestSlot.getDamageValue();
                        int maxDurability = chestSlot.getMaxDamage();
                        info("Current Elytra: " + durability + "/" + maxDurability + " durability");
                    } else {
                        info("No Elytra currently equipped");
                    }
                }

                return SINGLE_SUCCESS;
            })
            .then(literal("toggle")
                .executes(context -> {
                    AutoElytraRepair repairModule = Modules.get().get(AutoElytraRepair.class);
                    if (repairModule == null) {
                        error("Auto Elytra Repair module not found.");
                        return SINGLE_SUCCESS;
                    }

                    repairModule.toggle();
                    info("Auto Elytra Repair: " + (repairModule.isActive() ? "§aEnabled" : "§cDisabled"));
                    return SINGLE_SUCCESS;
                })
            )
        );

        // Default help when no arguments
        builder.executes(context -> {
            info("Use §7.stashhunter help §ffor command usage.");
            return SINGLE_SUCCESS;
        });
    }
    /**
     * Parses a coordinate string that can be either a number or relative (~)
     * @param coordStr The coordinate string (e.g., "100", "~", "~50", "~-25")
     * @param isX Whether this is an X coordinate (true) or Z coordinate (false)
     * @return The parsed absolute coordinate
     */
    private int parseCoordinate(String coordStr, boolean isX) throws NumberFormatException {
        if (MeteorClient.mc.player == null) {
            throw new NumberFormatException("Player is null");
        }

        coordStr = coordStr.trim();

        if (coordStr.equals("~")) {
            // Pure relative - use current position
            return isX ? (int) MeteorClient.mc.player.getX() : (int) MeteorClient.mc.player.getZ();
        } else if (coordStr.startsWith("~")) {
            // Relative with offset (e.g., ~100, ~-50)
            String offsetStr = coordStr.substring(1);
            int offset = Integer.parseInt(offsetStr);
            int currentCoord = isX ? (int) MeteorClient.mc.player.getX() : (int) MeteorClient.mc.player.getZ();
            return currentCoord + offset;
        } else {
            // Absolute coordinate
            return Integer.parseInt(coordStr);
        }
    }

    // Where the seed came from (never the seed itself) and whether the structure filter can use it.
    private int seedStatus() {
        Optional<ResolvedSeed> seed = SeedService.resolved();
        if (seed.isEmpty()) {
            info("No world seed - use .sh seed <seed>");
            return SINGLE_SUCCESS;
        }
        info("World seed: set (%s)", seed.get().source().label());
        String filter;
        if (!useSeedStructures()) filter = "off (use-seed-structures)";
        else if (!SeedService.hasWorldgenData()) filter = "off (no structure data)";
        else if (SeedService.mismatch()) filter = "off (seed placement does not match this server)";
        else filter = "on";
        info("Seed structure filter: %s", filter);
        return SINGLE_SUCCESS;
    }

    // Looked up by name: stash-hunter owns the setting, and without it the filter counts as on.
    private static boolean useSeedStructures() {
        StashHunterModule module = Modules.get().get(StashHunterModule.class);
        Setting<?> setting = module == null ? null : module.settings.get("use-seed-structures");
        return setting == null || !Boolean.FALSE.equals(setting.get());
    }

    // A running elytra repair has paused the flight itself; tell it not to resume afterwards.
    private static boolean keepPausedAfterRepair() {
        AutoElytraRepair repair = Modules.get().get(AutoElytraRepair.class);
        if (repair == null || !repair.isActive() || !repair.isRepairing()) return false;
        repair.keepFlightPaused();
        return true;
    }

    private int startScanning(int x1, int z1, int x2, int z2, int stripWidth) {
        if (ElytraController.isActive()) {
            error("Stash hunter is already active! Use '.stashhunter stop' first.");
            return SINGLE_SUCCESS;
        }

        // Validate coordinates
        if (Math.abs(x2 - x1) < 100 || Math.abs(z2 - z1) < 100) {
            error("Scan area too small! Minimum area should be 100x100 blocks.");
            return SINGLE_SUCCESS;
        }

        if (Math.abs(x2 - x1) > 50000 || Math.abs(z2 - z1) > 50000) {
            error("Scan area too large! Maximum area should be 50000x50000 blocks.");
            return SINGLE_SUCCESS;
        }

        // Calculate area and estimated time
        long area = Math.abs((long)(x2 - x1) * (z2 - z1));
        long estimatedWaypoints = GridWaypoints.count(x1, x2, stripWidth);

        info("Starting stash finding process:");
        info("§7Area: §f" + area + " blocks²");
        info("§7From: §f(" + x1 + ", " + z1 + ") §7to §f(" + x2 + ", " + z2 + ")");
        info("§7Strip width: §f" + stripWidth + " blocks");
        info("§7Estimated waypoints: §f" + estimatedWaypoints);
        info("§7Make sure you have an Elytra equipped and are at flight altitude!");

        ensureModuleActive();
        ElytraController.start(x1, z1, x2, z2, stripWidth);
        return SINGLE_SUCCESS;
    }

    private int startSpiral(int centerX, int centerZ, int radius, int gap) {
        if (ElytraController.isActive()) {
            error("Stash hunter is already active! Use '.stashhunter stop' first.");
            return SINGLE_SUCCESS;
        }

        // Same bounds as the rectangle mode: 50..25000 radius = 100..50000 blocks across.
        if (radius < 50) {
            error("Spiral radius too small! Minimum is 50 blocks.");
            return SINGLE_SUCCESS;
        }
        if (radius > 25000) {
            error("Spiral radius too large! Maximum is 25000 blocks.");
            return SINGLE_SUCCESS;
        }

        List<Vec3> path = SpiralWaypoints.generate(centerX, centerZ, radius, gap, Config.flightAltitude);

        info("Starting spiral search:");
        info("§7Center: §f(" + centerX + ", " + centerZ + ")");
        info("§7Radius: §f" + radius + " blocks");
        info("§7Gap: §f" + gap + " blocks");
        info("§7Waypoints: §f" + path.size());
        info("§7Flight path: §f" + km(WaypointPath.length(path)) + " km");
        // Each pass only scans scan-radius to either side, so a wider gap leaves bands between the rings.
        int covered = 2 * Config.scanRadius;
        if (gap > covered) {
            warning("Gap %d is wider than twice the scan-radius (%d): bands of %d blocks between the rings stay unscanned.",
                gap, Config.scanRadius, gap - covered);
        }
        info("§7Make sure you have an Elytra equipped and are at flight altitude!");

        ensureModuleActive();
        ElytraController.start(path);
        return SINGLE_SUCCESS;
    }

    private static String km(double blocks) {
        return String.format(Locale.ROOT, "%.1f", blocks / 1000);
    }

    private int resumeTrip(TripData trip, String missing) {
        if (ElytraController.isActive()) {
            error("Stash hunter is already active.");
        } else if (trip == null) {
            error("%s", missing);
        } else if (TripHistory.isComplete(trip)) {
            error("Trip %s is already complete.", describe(trip));
        } else {
            ensureModuleActive();
            if (ElytraController.resume(trip)) info("Resumed trip %s at waypoint %d/%d.", describe(trip), trip.currentWaypoint + 1, trip.waypoints.size());
            else error("Could not resume trip %s.", describe(trip));
        }
        return SINGLE_SUCCESS;
    }

    // The trip the running flight saves to; otherwise the latest saved one.
    private static TripData runningOrLatestTrip() {
        if (ElytraController.isActive()) {
            TripData running = TripManager.getTrip(ElytraController.getTripTimestamp());
            if (running != null) return running;
        }
        return TripManager.getLatestTrip();
    }

    private static List<String> tripNames() {
        return TripManager.getTrips().stream().map(trip -> trip.name).filter(Objects::nonNull).toList();
    }

    // "\"north\" (1731150000000)" or just the timestamp.
    private static String describe(TripData trip) {
        return trip.name != null ? "\"" + trip.name + "\" (" + trip.timestamp + ")" : String.valueOf(trip.timestamp);
    }

    // ElytraController is only ticked by StashHunterModule; without it a started flight never moves.
    private void ensureModuleActive() {
        StashHunterModule module = Modules.get().get(StashHunterModule.class);
        if (module != null && !module.isActive()) {
            module.toggle();
            info("Enabled the stash-hunter module, which drives the flight.");
        }
    }
}
