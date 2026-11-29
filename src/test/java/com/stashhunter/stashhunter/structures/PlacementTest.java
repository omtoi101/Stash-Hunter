package com.stashhunter.stashhunter.structures;

import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class PlacementTest {
    private static final long SEED = 20261128L;

    private static WorldgenData data;

    @BeforeAll
    static void load() {
        data = WorldgenData.loadFromJar().orElseThrow();
    }

    private static RandomSpread spread(String name) {
        return assertInstanceOf(RandomSpread.class, data.set(name).placement());
    }

    private static final Function<String, RandomSpread> OTHER_SETS = PlacementTest::spread;

    @Test
    void onePotentialStartPerRegion() {
        RandomSpread villages = spread("minecraft:villages");
        int starts = 0;
        long first = SpreadPlacement.potentialStart(SEED, villages, 0, 0);
        for (int x = 0; x < 34; x++) {
            for (int z = 0; z < 34; z++) {
                long potential = SpreadPlacement.potentialStart(SEED, villages, x, z);
                assertEquals(first, potential, "one potential chunk for the whole region");
                if (potential == ChunkPos.pack(x, z)) starts++;
            }
        }
        assertEquals(1, starts);
        // The potential chunk keeps a margin of `separation` to the next region.
        assertTrue(ChunkPos.getX(first) < 34 - 8 && ChunkPos.getZ(first) < 34 - 8);
    }

    @Test
    void negativeChunksUseFloorDivRegions() {
        RandomSpread villages = spread("minecraft:villages");
        assertEquals(SpreadPlacement.potentialStart(SEED, villages, -34, -34),
                SpreadPlacement.potentialStart(SEED, villages, -1, -1));
        assertNotEquals(SpreadPlacement.potentialStart(SEED, villages, 0, 0),
                SpreadPlacement.potentialStart(SEED, villages, -1, -1));
    }

    @Test
    void outpostNextToVillageStartIsForbidden() {
        RandomSpread outposts = spread("minecraft:pillager_outposts");
        RandomSpread villages = spread("minecraft:villages");
        assertEquals("minecraft:villages", outposts.exclusionSet());
        boolean foundForbidden = false;
        boolean foundAllowed = false;
        for (int region = 0; region < 400 && !(foundForbidden && foundAllowed); region++) {
            int rx = region % 20 - 10;
            int rz = region / 20 - 10;
            long potential = SpreadPlacement.potentialStart(SEED, outposts, rx * outposts.spacing(), rz * outposts.spacing());
            int cx = ChunkPos.getX(potential);
            int cz = ChunkPos.getZ(potential);
            if (!SpreadPlacement.passesFrequency(SEED, outposts, cx, cz)) continue;
            boolean villageNear = false;
            for (int dx = -10; dx <= 10 && !villageNear; dx++) {
                for (int dz = -10; dz <= 10 && !villageNear; dz++) {
                    villageNear = SpreadPlacement.isStart(SEED, villages, cx + dx, cz + dz, OTHER_SETS);
                }
            }
            boolean start = SpreadPlacement.isStart(SEED, outposts, cx, cz, OTHER_SETS);
            if (villageNear) {
                assertFalse(start, "outpost at " + cx + "," + cz + " lies within 10 chunks of a village start");
                foundForbidden = true;
            } else {
                assertTrue(start, "outpost at " + cx + "," + cz + " has no village nearby");
                foundAllowed = true;
            }
        }
        assertTrue(foundForbidden);
        assertTrue(foundAllowed);
    }

    @Test
    void ringPositionCount() {
        ConcentricRings strongholds = assertInstanceOf(ConcentricRings.class, data.set("minecraft:strongholds").placement());
        List<Long> positions = RingPlacement.positions(SEED, strongholds);
        assertEquals(128, positions.size());
        // The first ring lies between 1280 and 2816 blocks from the origin (distance 32 chunks).
        long first = positions.get(0);
        double blocks = Math.hypot(ChunkPos.getX(first) * 16.0, ChunkPos.getZ(first) * 16.0);
        assertTrue(blocks > 1000 && blocks < 3200, "first ring distance " + blocks);
    }

    @Test
    void basaltDeltasAlwaysPickFortress() {
        StructureSet complexes = data.set("minecraft:nether_complexes");
        for (int i = 0; i < 200; i++) {
            Optional<String> picked = StructurePick.pick(SEED, i * 7 - 700, i * 13 - 1300, complexes.structures(),
                    id -> data.biomesOf(id).contains("minecraft:basalt_deltas"));
            assertEquals(Optional.of("minecraft:fortress"), picked);
        }
    }

    @Test
    void plainsPickPlainsVillage() {
        StructureSet villages = data.set("minecraft:villages");
        for (int i = 0; i < 50; i++) {
            assertEquals(Optional.of("minecraft:village_plains"),
                    StructurePick.pick(SEED, i * 34, -i * 34, villages.structures(), "minecraft:village_plains"::equals));
        }
    }

    @Test
    void noValidBiomeIsEmpty() {
        StructureSet villages = data.set("minecraft:villages");
        assertEquals(Optional.empty(), StructurePick.pick(SEED, 3, 5, villages.structures(), id -> false));
        StructureSet mansions = data.set("minecraft:woodland_mansions");
        assertEquals(Optional.empty(), StructurePick.pick(SEED, 3, 5, mansions.structures(), id -> false));
    }
}
