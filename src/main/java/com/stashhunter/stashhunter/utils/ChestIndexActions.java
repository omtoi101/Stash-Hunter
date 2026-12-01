package com.stashhunter.stashhunter.utils;

import com.stashhunter.stashhunter.baritone.BaritoneBridge;
import com.stashhunter.stashhunter.modules.ChestIndexer;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.waypoints.Waypoint;
import meteordevelopment.meteorclient.systems.waypoints.Waypoints;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.meteorclient.utils.world.Dimension;
import net.minecraft.core.BlockPos;

/**
 * What a click on a chest-index result does, for the chat links of .chest-index and the buttons of
 * its window. Both can run long after the search and on another server, so every action names the
 * server the entry was found on and refuses a different one.
 */
public final class ChestIndexActions {
    // Marks the waypoints these actions add, so a second click on the same result doesn't add another.
    public static final String WAYPOINT_SUFFIX = " (chest-index)";

    private ChestIndexActions() {}

    /**
     * Sends Baritone next to the container (and opens it on arrival with open-after-walk). Without
     * Baritone the coordinates are copied to the clipboard instead.
     */
    public static void walkTo(ChestIndex.Entry entry, String server) {
        if (!sameServer(server)) return;
        ChestIndex.Pos pos = entry.pos();
        BlockPos target = new BlockPos(pos.x(), pos.y(), pos.z());
        if (!entry.dimension().equals(ChestIndexer.currentDimension())) {
            ChatUtils.error("That container is in %s.", entry.dimension());
        } else if (!BaritoneBridge.isModLoaded()) {
            MeteorClient.mc.keyboardHandler.setClipboard(pos.x() + " " + pos.y() + " " + pos.z());
            ChatUtils.info("Baritone isn't installed - copied the coordinates %s.", target.toShortString());
        } else if (ElytraController.isActive()) {
            ChatUtils.error("Stop the stash hunter flight first (.stashhunter stop).");
        } else if (Modules.get().get(ChestIndexer.class).walkTo(target)) {
            ChatUtils.info("Baritone is walking to %s.", target.toShortString());
        } else {
            ChatUtils.error("Baritone isn't available.");
        }
    }

    /** Adds a Meteor waypoint named "label (chest-index)" at the container, unless there already is one. */
    public static void addWaypoint(ChestIndex.Entry entry, String label, String server) {
        if (!sameServer(server)) return;
        Dimension dimension = DimensionIds.toMeteor(entry.dimension()); // Meteor waypoints know only the vanilla dimensions
        if (dimension == null) {
            ChatUtils.error("Meteor waypoints don't support %s.", entry.dimension());
            return;
        }
        ChestIndex.Pos at = entry.pos();
        BlockPos pos = new BlockPos(at.x(), at.y(), at.z());
        for (Waypoint waypoint : Waypoints.get()) {
            if (waypoint.dimension.get() == dimension && waypoint.pos.get().equals(pos) && waypoint.name.get().endsWith(WAYPOINT_SUFFIX)) {
                ChatUtils.info("There already is a waypoint for this container: \"%s\".", waypoint.name.get());
                return;
            }
        }
        String name = label + WAYPOINT_SUFFIX;
        Waypoints.get().add(new Waypoint.Builder().name(name).pos(pos).dimension(dimension).build());
        ChatUtils.info("Added waypoint \"%s\" at %s.", name, pos.toShortString());
    }

    private static boolean sameServer(String server) {
        if (MeteorClient.mc.level == null) {
            ChatUtils.error("Join a world first.");
            return false;
        }
        if (!server.equals(ServerKey.current())) {
            ChatUtils.error("That search result is from another server.");
            return false;
        }
        return true;
    }
}
