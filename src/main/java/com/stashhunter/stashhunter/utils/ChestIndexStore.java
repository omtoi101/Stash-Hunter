package com.stashhunter.stashhunter.utils;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.orbit.EventHandler;

import java.nio.file.Path;

/**
 * Owns the chest index of the current server: loaded on first access, saved every 1200 ticks and
 * when the world is left, whether or not the chest-index module is on. Client thread only.
 */
public final class ChestIndexStore {
    private static final Path INDEX_DIR = MeteorClient.FOLDER.toPath().resolve("StashHunter").resolve("chest-index");
    private static final int SAVE_INTERVAL_TICKS = 1200;

    private static ChestIndex index;
    private static int ticksSinceSave;

    private ChestIndexStore() {}

    public static void init() {
        MeteorClient.EVENT_BUS.subscribe(new ChestIndexStore());
    }

    /** The index of the current server, or null outside a world. */
    public static ChestIndex current() {
        if (index == null && MeteorClient.mc.level != null) {
            index = ChestIndex.load(INDEX_DIR.resolve(ServerKey.current() + ".json"));
        }
        return index;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (index == null) return;
        if (++ticksSinceSave >= SAVE_INTERVAL_TICKS) {
            ticksSinceSave = 0;
            index.saveIfDirty();
        }
    }

    @EventHandler
    private void onGameLeft(GameLeftEvent event) {
        // Also runs when the game window is closed from a world: wait for the write there.
        if (index != null) index.close();
        index = null; // the next server has its own file
        ticksSinceSave = 0;
    }
}
