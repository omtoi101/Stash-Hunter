package com.stashhunter.stashhunter.structures;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class WorldgenDataTest {
    private static WorldgenData data;

    @BeforeAll
    static void load() {
        data = WorldgenData.loadFromJar().orElseThrow();
    }

    private static RandomSpread spread(String name) {
        return assertInstanceOf(RandomSpread.class, data.set(name).placement());
    }

    @Test
    void allSetsLoadFromThe263Jar() {
        assertEquals(16, data.sets().size());
        assertEquals(WorldgenData.SETS.size(), data.sets().size());
    }

    @Test
    void villagesSpacing() {
        RandomSpread villages = spread("minecraft:villages");
        assertEquals(34, villages.spacing());
        assertEquals(8, villages.separation());
        assertEquals(10387312, villages.salt());
        assertFalse(villages.triangular());
    }

    @Test
    void mineshaftsUseLegacyType3Frequency() {
        RandomSpread mineshafts = spread("minecraft:mineshafts");
        assertEquals(FrequencyReduction.LEGACY_TYPE_3, mineshafts.reduction());
        assertEquals(0.004f, mineshafts.frequency());
    }

    @Test
    void outpostsAreExcludedNearVillages() {
        RandomSpread outposts = spread("minecraft:pillager_outposts");
        assertEquals("minecraft:villages", outposts.exclusionSet());
        assertEquals(10, outposts.exclusionChunks());
    }

    @Test
    void strongholdsAreConcentricRings() {
        assertEquals(new ConcentricRings(32, 128, 3), data.set("minecraft:strongholds").placement());
    }

    @Test
    void netherComplexesHoldFortressAndBastion() {
        List<WeightedStructure> structures = data.set("minecraft:nether_complexes").structures();
        assertEquals(List.of("minecraft:fortress", "minecraft:bastion_remnant"),
                structures.stream().map(WeightedStructure::id).toList());
        assertEquals(List.of(2, 3), structures.stream().map(WeightedStructure::weight).toList());
    }

    @Test
    void biomeTagsResolveNested() {
        assertTrue(data.biomesOf("minecraft:village_plains").contains("minecraft:plains"));
    }

    @Test
    void ancientCityNeedsDeepDark() {
        assertEquals(Set.of("minecraft:deep_dark"), data.biomesOf("minecraft:ancient_city"));
    }

    @Test
    void bastionIsNotInBasaltDeltas() {
        assertFalse(data.biomesOf("minecraft:bastion_remnant").contains("minecraft:basalt_deltas"));
        assertTrue(data.biomesOf("minecraft:fortress").contains("minecraft:basalt_deltas"));
    }

    @Test
    void parseSetAppliesDefaults() {
        JsonObject json = JsonParser.parseString("""
                {"placement": {"type": "minecraft:random_spread", "spacing": 20, "separation": 6, "salt": 42},
                 "structures": [{"structure": "minecraft:foo", "weight": 1}]}
                """).getAsJsonObject();
        StructureSet set = WorldgenData.parseSet("minecraft:foos", json);
        RandomSpread placement = assertInstanceOf(RandomSpread.class, set.placement());
        assertFalse(placement.triangular());
        assertEquals(1.0f, placement.frequency());
        assertEquals(FrequencyReduction.DEFAULT, placement.reduction());
        assertNull(placement.exclusionSet());
        assertEquals(List.of(new WeightedStructure("minecraft:foo", 1)), set.structures());
    }
}
