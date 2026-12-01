package com.stashhunter.stashhunter.structures;

import com.stashhunter.stashhunter.modules.NewerNewChunks;
import com.stashhunter.stashhunter.modules.SlimeChunkOverlay;
import com.stashhunter.stashhunter.utils.ServerKey;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.game.GameJoinedEvent;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.world.ChunkDataEvent;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import meteordevelopment.meteorclient.utils.world.Dimension;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.nio.file.Path;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * The world seed of the current server and the structure locator built from it. Client thread
 * only. The seed never leaves the machine: nothing here logs it, and chat only says where it came
 * from (.sh seed show is the one place that prints it).
 */
public final class SeedService {
    private static final String PREFIX = "Stash-Hunter";
    private static final Path FILE = MeteorClient.FOLDER.toPath().resolve("StashHunter").resolve("seeds.json");

    private static SeedStore store;
    private static Optional<WorldgenData> data = Optional.empty();
    // Key of the joined server; null outside a world.
    private static String server;
    private static StructureLocator locator;
    private static long locatorSeed;
    // Seed of the integrated server it was read from; a world's seed never changes while it runs.
    private static IntegratedServer seedServer;
    private static long serverSeed;

    private SeedService() {}

    public static void init() {
        store = SeedStore.load(FILE);
        data = WorldgenData.loadFromJar();
        MeteorClient.EVENT_BUS.subscribe(new Listener());
    }

    public static Optional<ResolvedSeed> resolved() {
        String key = server();
        if (store == null || key == null) return Optional.empty();
        return store.resolve(key, singleplayerSeed());
    }

    public static OptionalLong seed() {
        Optional<ResolvedSeed> resolved = resolved();
        return resolved.isPresent() ? OptionalLong.of(resolved.get().seed()) : OptionalLong.empty();
    }

    /** False when the structure sets could not be read from the Minecraft jar. */
    public static boolean hasWorldgenData() {
        return data.isPresent();
    }

    /** Whether the self-check found that the seed's structure placement does not match this server. */
    public static boolean mismatch() {
        String key = server();
        return store != null && key != null && store.mismatch(key);
    }

    /** The current server's name as used for the seed file, or null outside a world. */
    public static String serverName() {
        return server();
    }

    /**
     * The locator for the current seed: null without a seed, without structure data or after a
     * mismatch on this server. A new one is built (and the loaded chunks replayed) when the seed changes.
     */
    public static StructureLocator locator() {
        Optional<ResolvedSeed> resolved = resolved();
        if (resolved.isEmpty() || data.isEmpty() || mismatch()) {
            locator = null;
            return null;
        }
        long seed = resolved.get().seed();
        if (locator == null || locatorSeed != seed) {
            locator = new StructureLocator(seed, data.get());
            locatorSeed = seed;
            locator.setOldGeneration(SeedService::isOldGeneration);
            replayLoadedChunks(locator);
        }
        return locator;
    }

    public static void setManual(long seed) {
        String key = server();
        if (store == null || key == null) return;
        store.setManual(key, seed);
        locator();
    }

    /** Removes the stored seeds of this server; a singleplayer world's own seed still applies. */
    public static void clear() {
        String key = server();
        if (store == null || key == null) return;
        store.clear(key);
        locator();
    }

    public static void fromSeedCracker(long seed) {
        String key = server();
        if (store == null || key == null) return;
        store.setSeedCracker(key, seed);
        boolean manualWins = resolved().map(r -> r.source() == SeedSource.MANUAL).orElse(false);
        ChatUtils.infoPrefix(PREFIX, manualWins
            ? "World seed received from SeedCracker X (manual seed still applies)"
            : "World seed received from SeedCracker X");
        locator();
    }

    /** Turns the locator off for this server until its seed changes or is cleared. */
    public static void reportMismatch() {
        String key = server();
        if (store == null || key == null) return;
        store.setMismatch(key, true);
        locator = null;
    }

    // Servers without server data all share the key "unknown", so a seed stored there would reach other servers:
    // for the seed store they count as no server (no seed, .sh seed refuses, SeedCracker and migration ignored).
    private static String server() {
        if (server == null && Minecraft.getInstance().level != null) server = ServerKey.current();
        return ServerKey.UNKNOWN.equals(server) ? null : server;
    }

    private static OptionalLong singleplayerSeed() {
        IntegratedServer integrated = Minecraft.getInstance().getSingleplayerServer();
        if (integrated == null) {
            seedServer = null;
            return OptionalLong.empty();
        }
        if (integrated != seedServer) {
            // overworld() is a plain map lookup and is null while the server starts or stops.
            ServerLevel overworld = integrated.overworld();
            if (overworld == null) return OptionalLong.empty();
            serverSeed = overworld.getSeed();
            seedServer = integrated;
        }
        return OptionalLong.of(serverSeed);
    }

    // Start chunks NewerNewChunks knows as old generation (pre-1.18); it only tracks the current dimension.
    private static boolean isOldGeneration(Dimension dim, long chunk) {
        NewerNewChunks newChunks = Modules.get().get(NewerNewChunks.class);
        if (newChunks == null || !newChunks.isActive() || dim != PlayerUtils.getDimension()) return false;
        return newChunks.isOldGenerationChunk(new ChunkPos(ChunkPos.getX(chunk), ChunkPos.getZ(chunk)));
    }

    // A new locator has not seen the chunks that were already loaded: give it everything in render distance.
    private static void replayLoadedChunks(StructureLocator target) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Dimension dim = PlayerUtils.getDimension();
        int r = mc.options.getEffectiveRenderDistance();
        int cx = mc.player.chunkPosition().x();
        int cz = mc.player.chunkPosition().z();
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                LevelChunk chunk = mc.level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk != null) target.chunkSeen(dim, x, z, new ChunkBiomes(chunk));
            }
        }
    }

    // The old global slime-chunks world-seed goes to the first server joined after the update, never to
    // a second one. Singleplayer is skipped: the setting was ignored there, the world's own seed applies.
    private static void migrateLegacySeed() {
        SlimeChunkOverlay slimeChunks = Modules.get().get(SlimeChunkOverlay.class);
        String key = server();
        if (slimeChunks == null || store == null || key == null) return;
        if (Minecraft.getInstance().hasSingleplayerServer()) return;
        String legacy = slimeChunks.legacyWorldSeed();
        if (legacy.isBlank()) return;
        if (store.migrateLegacy(key, legacy).isPresent()) {
            ChatUtils.infoPrefix(PREFIX, "Assigned the old slime-chunks world-seed to %s.", key);
        }
        // Cleared even when this server already had a seed, so no later server can receive it.
        slimeChunks.clearLegacyWorldSeed();
    }

    private static final class Listener {
        @EventHandler
        private void onGameJoined(GameJoinedEvent event) {
            server = ServerKey.current();
            locator = null;
            seedServer = null;
            migrateLegacySeed();
            locator();
        }

        @EventHandler
        private void onGameLeft(GameLeftEvent event) {
            server = null;
            locator = null;
            seedServer = null;
        }

        @EventHandler
        private void onChunkData(ChunkDataEvent event) {
            StructureLocator current = locator();
            if (current == null) return;
            LevelChunk chunk = event.chunk();
            current.chunkSeen(PlayerUtils.getDimension(), chunk.getPos().x(), chunk.getPos().z(), new ChunkBiomes(chunk));
        }
    }
}
