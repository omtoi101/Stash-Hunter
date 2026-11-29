package com.stashhunter.stashhunter.structures;

import meteordevelopment.meteorclient.utils.world.Dimension;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Function;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class StructureLocatorTest {
    private static final long SEED = 20261128L;
    private static final int SURFACE = 70;
    private static final String PLAINS = "minecraft:plains";
    private static final String NETHER_WASTES = "minecraft:nether_wastes";

    private static WorldgenData data;
    private static final Function<String, RandomSpread> OTHER_SETS = StructureLocatorTest::spread;

    @BeforeAll
    static void load() {
        data = WorldgenData.loadFromJar().orElseThrow();
    }

    private static RandomSpread spread(String name) {
        return assertInstanceOf(RandomSpread.class, data.set(name).placement());
    }

    private static BiomeSampler biome(String id) {
        return biome(id, SURFACE);
    }

    /** One biome everywhere, terrain at the given height in every column. */
    private static BiomeSampler biome(String id, int terrain) {
        return new BiomeSampler() {
            @Override
            public String biomeAt(int y) {
                return id;
            }

            @Override
            public int surfaceY() {
                return SURFACE;
            }

            @Override
            public int heightAt(int blockX, int blockZ) {
                return terrain;
            }
        };
    }

    /** True if no other random-spread set has a start in this chunk, so only the wanted set can be recorded. */
    private static boolean soleStart(String setName, int x, int z) {
        for (StructureSet other : data.sets()) {
            if (other.name().equals(setName) || !(other.placement() instanceof RandomSpread p)) continue;
            if (SpreadPlacement.isStart(SEED, p, x, z, OTHER_SETS)) return false;
        }
        return true;
    }

    /** Start chunks of a set near 0,0 (nearest first) whose pick in the given biome is accepted. */
    private static List<Long> starts(String setName, String biome, Predicate<String> wantedPick, int count) {
        StructureSet set = data.set(setName);
        RandomSpread p = spread(setName);
        Predicate<String> valid = id -> data.biomesOf(id).contains(biome);
        List<Long> result = new ArrayList<>();
        int regions = Math.max(4, 200 / p.spacing());
        for (int rx = -regions; rx <= regions; rx++) {
            for (int rz = -regions; rz <= regions; rz++) {
                long potential = SpreadPlacement.potentialStart(SEED, p, rx * p.spacing(), rz * p.spacing());
                int x = ChunkPos.getX(potential);
                int z = ChunkPos.getZ(potential);
                if (!SpreadPlacement.isStart(SEED, p, x, z, OTHER_SETS)) continue;
                Optional<String> pick = StructurePick.pick(SEED, x, z, set.structures(), valid);
                if (pick.isEmpty() || !wantedPick.test(pick.get()) || !soleStart(setName, x, z)) continue;
                result.add(potential);
            }
        }
        result.sort(Comparator.comparingLong(c -> (long) ChunkPos.getX(c) * ChunkPos.getX(c)
                + (long) ChunkPos.getZ(c) * ChunkPos.getZ(c)));
        assertTrue(result.size() >= count, "found " + result.size() + " starts of " + setName);
        return result.subList(0, count);
    }

    private static long villageStart() {
        return starts("minecraft:villages", PLAINS, id -> true, 1).get(0);
    }

    private static long bastionStart() {
        return starts("minecraft:nether_complexes", NETHER_WASTES, "minecraft:bastion_remnant"::equals, 1).get(0);
    }

    private static int centerX(long chunk) {
        return ChunkPos.getX(chunk) * 16 + 8;
    }

    private static int centerZ(long chunk) {
        return ChunkPos.getZ(chunk) * 16 + 8;
    }

    private static StructureLocator locator() {
        return new StructureLocator(SEED, data);
    }

    private static void see(StructureLocator locator, Dimension dim, long chunk, String biome) {
        locator.chunkSeen(dim, ChunkPos.getX(chunk), ChunkPos.getZ(chunk), biome(biome));
    }

    /** A chest 20 blocks east of the start chunk's centre, two blocks above the surface. */
    private static BlockPos chestNear(long chunk) {
        return new BlockPos(centerX(chunk) + 20, SURFACE + 2, centerZ(chunk));
    }

    @Test
    void chestInConfirmedVillageIsAHit() {
        long start = villageStart();
        StructureLocator locator = locator();
        see(locator, Dimension.Overworld, start, PLAINS);
        assertEquals(Optional.of(new StructureHit(StructureKind.VILLAGE, start)),
                locator.structureAt(Dimension.Overworld, chestNear(start)));
    }

    @Test
    void unseenStartNeverFilters() {
        long start = villageStart();
        StructureLocator locator = locator();
        assertEquals(Optional.empty(), locator.structureAt(Dimension.Overworld, chestNear(start)));
        assertTrue(locator.hasOpenCandidateNear(Dimension.Overworld, chestNear(start)));
    }

    @Test
    void wrongBiomeIsNoStart() {
        long start = villageStart();
        StructureLocator locator = locator();
        // See every chunk around the village in the void, so no other set's start stays open either.
        for (int dx = -12; dx <= 12; dx++) {
            for (int dz = -12; dz <= 12; dz++) {
                see(locator, Dimension.Overworld, ChunkPos.pack(ChunkPos.getX(start) + dx, ChunkPos.getZ(start) + dz),
                        "minecraft:the_void");
            }
        }
        assertEquals(Optional.empty(), locator.structureAt(Dimension.Overworld, chestNear(start)));
        assertFalse(locator.hasOpenCandidateNear(Dimension.Overworld, chestNear(start)));
    }

    @Test
    void outsideRadiusOrHeightIsNoHit() {
        long start = villageStart();
        StructureLocator locator = locator();
        see(locator, Dimension.Overworld, start, PLAINS);
        assertEquals(Optional.empty(), locator.structureAt(Dimension.Overworld,
                new BlockPos(centerX(start) + 120, SURFACE + 2, centerZ(start))));
        assertEquals(Optional.empty(), locator.structureAt(Dimension.Overworld,
                new BlockPos(centerX(start) + 20, -40, centerZ(start))));
    }

    @Test
    void oldGenerationStartDoesNotFilter() {
        long start = villageStart();
        StructureLocator locator = locator();
        locator.setOldGeneration((dim, chunk) -> dim == Dimension.Overworld && chunk == start);
        see(locator, Dimension.Overworld, start, PLAINS);
        assertEquals(Optional.empty(), locator.structureAt(Dimension.Overworld, chestNear(start)));
    }

    @Test
    void mineshaftNeverFiltersAndIsNeverJudged() {
        long start = -1;
        RandomSpread mineshafts = spread("minecraft:mineshafts");
        search:
        for (int x = 0; x < 400; x++) {
            for (int z = 0; z < 400; z++) {
                if (SpreadPlacement.isStart(SEED, mineshafts, x, z, OTHER_SETS) && soleStart("minecraft:mineshafts", x, z)
                        && StructurePick.pick(SEED, x, z, data.set("minecraft:mineshafts").structures(),
                                id -> data.biomesOf(id).contains(PLAINS)).isPresent()) {
                    start = ChunkPos.pack(x, z);
                    break search;
                }
            }
        }
        assertNotEquals(-1, start);
        StructureLocator locator = locator();
        see(locator, Dimension.Overworld, start, PLAINS);
        assertEquals(Optional.empty(), locator.structureAt(Dimension.Overworld,
                new BlockPos(centerX(start) + 4, 30, centerZ(start))));
        // Its loot lies in chest minecarts, which a wrong seed would find just as often: it never counts.
        locator.judge(Dimension.Overworld, chunk -> true, (kind, min, max) -> true);
        assertEquals(0, locator.check().judged());
    }

    @Test
    void strongholdIsConfirmedWithoutChunk() {
        long ring = RingPlacement.positions(SEED, assertInstanceOf(ConcentricRings.class,
                data.set("minecraft:strongholds").placement())).get(0);
        StructureLocator locator = locator();
        assertEquals(Optional.of(new StructureHit(StructureKind.STRONGHOLD, ring)),
                locator.structureAt(Dimension.Overworld, new BlockPos(centerX(ring) + 30, 20, centerZ(ring))));
    }

    @Test
    void seenStartsAreKeptPerDimension() {
        // Ruined portals exist in both dimensions, so the Nether lookup really consults the start memory.
        long start = starts("minecraft:ruined_portals", PLAINS, id -> true, 1).get(0);
        StructureLocator locator = locator();
        see(locator, Dimension.Overworld, start, PLAINS);
        BlockPos chest = new BlockPos(centerX(start) + 10, 64, centerZ(start));
        assertEquals(Optional.empty(), locator.structureAt(Dimension.Nether, chest));
        assertEquals(Optional.of(new StructureHit(StructureKind.RUINED_PORTAL, start)),
                locator.structureAt(Dimension.Overworld, chest));
    }

    @Test
    void startSeenAfterConstructionIsConfirmed() {
        long start = villageStart();
        StructureLocator locator = locator();
        assertEquals(Optional.empty(), locator.structureAt(Dimension.Overworld, chestNear(start)));
        see(locator, Dimension.Overworld, start, PLAINS);
        assertEquals(Optional.of(new StructureHit(StructureKind.VILLAGE, start)),
                locator.structureAt(Dimension.Overworld, chestNear(start)));
    }

    @Test
    void judgeWaitsForTheWholeArea() {
        long start = bastionStart();
        // The bastion box reaches 64 blocks from the chunk centre: four chunks out, beyond the old 5x5 area.
        long missing = ChunkPos.pack(ChunkPos.getX(start) + 4, ChunkPos.getZ(start) - 4);
        StructureLocator locator = locator();
        see(locator, Dimension.Nether, start, NETHER_WASTES);
        assertFalse(locator.judge(Dimension.Nether, chunk -> chunk != missing, (kind, min, max) -> true));
        assertEquals(0, locator.check().judged());
    }

    @Test
    void judgeRecordsEvidence() {
        long start = bastionStart();
        StructureLocator locator = locator();
        see(locator, Dimension.Nether, start, NETHER_WASTES);
        List<String> asked = new ArrayList<>();
        locator.judge(Dimension.Nether, chunk -> true, (kind, min, max) -> {
            asked.add(kind + " " + min.toShortString() + " " + max.toShortString());
            return true;
        });
        int x = ChunkPos.getX(start) * 16;
        int z = ChunkPos.getZ(start) * 16;
        assertEquals(List.of("BASTION " + (x + 8 - 64) + ", 20, " + (z + 8 - 64) + " " + (x + 8 + 64) + ", 120, "
                + (z + 8 + 64)), asked);
        assertEquals(1, locator.check().judged());
        assertEquals(1, locator.check().withEvidence());
        // Judged once only.
        locator.judge(Dimension.Nether, chunk -> true, (kind, min, max) -> true);
        assertEquals(1, locator.check().judged());
    }

    @Test
    void villagesAreNotJudged() {
        long start = villageStart();
        StructureLocator locator = locator();
        see(locator, Dimension.Overworld, start, PLAINS);
        locator.judge(Dimension.Overworld, chunk -> true, (kind, min, max) -> true);
        assertEquals(0, locator.check().judged());
    }

    @Test
    void judgeReportsMismatchOnce() {
        List<Long> starts = starts("minecraft:nether_complexes", NETHER_WASTES, id -> true, 12);
        StructureLocator locator = locator();
        int reports = 0;
        int reportedAt = -1;
        for (int i = 0; i < starts.size(); i++) {
            see(locator, Dimension.Nether, starts.get(i), NETHER_WASTES);
            if (locator.judge(Dimension.Nether, chunk -> true, (kind, min, max) -> false)) {
                reports++;
                reportedAt = i;
            }
        }
        assertFalse(locator.judge(Dimension.Nether, chunk -> true, (kind, min, max) -> false));
        assertEquals(1, reports);
        assertEquals(9, reportedAt, "the tenth judged start");
        assertTrue(locator.check().mismatch());
    }

    private static long endCityStart() {
        return starts("minecraft:end_cities", "minecraft:end_highlands", id -> true, 1).get(0);
    }

    private static long mansionStart() {
        return starts("minecraft:woodland_mansions", "minecraft:dark_forest", id -> true, 1).get(0);
    }

    @Test
    void lowEndCityTerrainIsNoStart() {
        long start = endCityStart();
        StructureLocator locator = locator();
        locator.chunkSeen(Dimension.End, ChunkPos.getX(start), ChunkPos.getZ(start), biome("minecraft:end_highlands", 59));
        assertEquals(Optional.empty(), locator.structureAt(Dimension.End, chestNear(start)));
    }

    @Test
    void highEndCityTerrainIsAStart() {
        long start = endCityStart();
        StructureLocator locator = locator();
        locator.chunkSeen(Dimension.End, ChunkPos.getX(start), ChunkPos.getZ(start), biome("minecraft:end_highlands", 60));
        assertEquals(Optional.of(new StructureHit(StructureKind.END_CITY, start)),
                locator.structureAt(Dimension.End, chestNear(start)));
    }

    @Test
    void lowMansionTerrainIsNoStart() {
        long start = mansionStart();
        StructureLocator locator = locator();
        locator.chunkSeen(Dimension.Overworld, ChunkPos.getX(start), ChunkPos.getZ(start), biome("minecraft:dark_forest", 50));
        assertEquals(Optional.empty(), locator.structureAt(Dimension.Overworld, chestNear(start)));
    }

    @Test
    void highMansionTerrainIsAStart() {
        long start = mansionStart();
        StructureLocator locator = locator();
        locator.chunkSeen(Dimension.Overworld, ChunkPos.getX(start), ChunkPos.getZ(start), biome("minecraft:dark_forest", 75));
        assertEquals(Optional.of(new StructureHit(StructureKind.MANSION, start)),
                locator.structureAt(Dimension.Overworld, chestNear(start)));
    }

    @Test
    void unknownTerrainKeepsTheStart() {
        // No column of the chunk known (outside the sampled chunk): today's behaviour, the start stands.
        long start = endCityStart();
        StructureLocator locator = locator();
        locator.chunkSeen(Dimension.End, ChunkPos.getX(start), ChunkPos.getZ(start),
                biome("minecraft:end_highlands", Integer.MIN_VALUE));
        assertEquals(Optional.of(new StructureHit(StructureKind.END_CITY, start)),
                locator.structureAt(Dimension.End, chestNear(start)));
    }

    @Test
    void terrainOnlyMattersForMansionsAndEndCities() {
        long start = villageStart();
        StructureLocator locator = locator();
        locator.chunkSeen(Dimension.Overworld, ChunkPos.getX(start), ChunkPos.getZ(start), biome(PLAINS, 10));
        assertEquals(Optional.of(new StructureHit(StructureKind.VILLAGE, start)),
                locator.structureAt(Dimension.Overworld, chestNear(start)));
    }

    @Test
    void lowestStartTerrainReadsFourCornersInsideTheChunk() {
        int cx = -3, cz = 5;
        List<String> asked = new ArrayList<>();
        OptionalInt lowest = StructurePick.lowestStartTerrain(SEED, cx, cz, (x, z) -> {
            asked.add(x + "," + z);
            assertEquals(cx, Math.floorDiv(x, 16));
            assertEquals(cz, Math.floorDiv(z, 16));
            return 100 + (x & 15) + (z & 15);
        });
        assertEquals(4, asked.size());
        assertTrue(asked.contains((cx * 16 + 7) + "," + (cz * 16 + 7)), "corner at block 7/7: " + asked);
        int min = asked.stream().mapToInt(s -> {
            String[] p = s.split(",");
            return 100 + (Integer.parseInt(p[0]) & 15) + (Integer.parseInt(p[1]) & 15);
        }).min().orElseThrow();
        assertEquals(OptionalInt.of(min), lowest);
    }

    @Test
    void lowestStartTerrainIgnoresUnknownColumns() {
        int bx = 7, bz = 7;
        assertEquals(OptionalInt.of(80), StructurePick.lowestStartTerrain(SEED, 0, 0,
                (x, z) -> x == bx && z == bz ? 80 : Integer.MIN_VALUE));
        assertEquals(OptionalInt.empty(), StructurePick.lowestStartTerrain(SEED, 0, 0,
                (x, z) -> Integer.MIN_VALUE));
    }

    @Test
    void cachedStartsMatchSpreadPlacement() {
        // Outposts have an exclusion zone around villages; the locator resolves it through its region cache.
        RandomSpread outposts = spread("minecraft:pillager_outposts");
        StructureLocator locator = locator();
        for (int rx = -8; rx <= 8; rx++) {
            for (int rz = -8; rz <= 8; rz++) {
                long potential = SpreadPlacement.potentialStart(SEED, outposts, rx * outposts.spacing(), rz * outposts.spacing());
                int x = ChunkPos.getX(potential);
                int z = ChunkPos.getZ(potential);
                assertEquals(SpreadPlacement.isStart(SEED, outposts, x, z, OTHER_SETS),
                        locator.isStart("minecraft:pillager_outposts", x, z), "outpost region " + rx + "," + rz);
            }
        }
    }
}
