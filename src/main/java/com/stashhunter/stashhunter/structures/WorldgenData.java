package com.stashhunter.stashhunter.structures;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Structure sets and the biomes of their structures, read from the Minecraft jar's worldgen data. */
public final class WorldgenData {
    private static final Logger LOG = LoggerFactory.getLogger(WorldgenData.class);

    public static final List<String> SETS = List.of(
            "minecraft:villages", "minecraft:mineshafts", "minecraft:ancient_cities", "minecraft:trial_chambers",
            "minecraft:strongholds", "minecraft:woodland_mansions", "minecraft:pillager_outposts", "minecraft:desert_pyramids",
            "minecraft:jungle_temples", "minecraft:shipwrecks", "minecraft:buried_treasures", "minecraft:igloos",
            "minecraft:ocean_ruins", "minecraft:ruined_portals", "minecraft:nether_complexes", "minecraft:end_cities");

    private final List<StructureSet> sets;
    private final Map<String, StructureSet> byName = new HashMap<>();
    private final Map<String, Set<String>> biomes;

    private WorldgenData(List<StructureSet> sets, Map<String, Set<String>> biomes) {
        this.sets = List.copyOf(sets);
        this.biomes = biomes;
        for (StructureSet set : sets) byName.put(set.name(), set);
    }

    public static Optional<WorldgenData> loadFromJar() {
        try {
            List<StructureSet> sets = new ArrayList<>();
            Map<String, Set<String>> biomes = new HashMap<>();
            for (String name : SETS) {
                StructureSet set = parseSet(name, readJson("data/minecraft/worldgen/structure_set/" + path(name) + ".json"));
                sets.add(set);
                for (WeightedStructure structure : set.structures()) {
                    if (!biomes.containsKey(structure.id())) biomes.put(structure.id(), loadBiomes(structure.id()));
                }
            }
            return Optional.of(new WorldgenData(sets, biomes));
        } catch (IOException | RuntimeException e) {
            LOG.warn("Could not read structure worldgen data from the Minecraft jar", e);
            return Optional.empty();
        }
    }

    public List<StructureSet> sets() {
        return sets;
    }

    public StructureSet set(String name) {
        return byName.get(name);
    }

    public Set<String> biomesOf(String structureId) {
        return biomes.getOrDefault(structureId, Set.of());
    }

    static StructureSet parseSet(String name, JsonObject json) {
        JsonObject p = json.getAsJsonObject("placement");
        String type = p.get("type").getAsString();
        Placement placement;
        if (type.equals("minecraft:random_spread")) {
            JsonObject zone = p.has("exclusion_zone") ? p.getAsJsonObject("exclusion_zone") : null;
            placement = new RandomSpread(
                    p.get("spacing").getAsInt(), p.get("separation").getAsInt(), p.get("salt").getAsInt(),
                    p.has("spread_type") && path(p.get("spread_type").getAsString()).equals("triangular"),
                    p.has("frequency") ? p.get("frequency").getAsFloat() : 1.0f,
                    p.has("frequency_reduction_method")
                            ? FrequencyReduction.valueOf(path(p.get("frequency_reduction_method").getAsString())
                                    .toUpperCase(Locale.ROOT))
                            : FrequencyReduction.DEFAULT,
                    zone == null ? null : zone.get("other_set").getAsString(),
                    zone == null ? 0 : zone.get("chunk_count").getAsInt());
        } else if (type.equals("minecraft:concentric_rings")) {
            placement = new ConcentricRings(p.get("distance").getAsInt(), p.get("count").getAsInt(), p.get("spread").getAsInt());
        } else {
            throw new IllegalArgumentException("Unknown placement type " + type + " in " + name);
        }
        List<WeightedStructure> structures = new ArrayList<>();
        for (JsonElement e : json.getAsJsonArray("structures")) {
            JsonObject o = e.getAsJsonObject();
            structures.add(new WeightedStructure(o.get("structure").getAsString(), o.get("weight").getAsInt()));
        }
        return new StructureSet(name, placement, List.copyOf(structures));
    }

    private static Set<String> loadBiomes(String structureId) throws IOException {
        JsonObject structure = readJson("data/minecraft/worldgen/structure/" + path(structureId) + ".json");
        Set<String> result = new HashSet<>();
        Set<String> visitedTags = new HashSet<>();
        JsonElement biomes = structure.get("biomes");
        if (biomes.isJsonArray()) {
            for (JsonElement e : biomes.getAsJsonArray()) addEntry(e.getAsString(), result, visitedTags);
        } else {
            addEntry(biomes.getAsString(), result, visitedTags);
        }
        return Set.copyOf(result);
    }

    private static void addEntry(String entry, Set<String> out, Set<String> visitedTags) throws IOException {
        if (!entry.startsWith("#")) {
            out.add(entry);
            return;
        }
        String tag = entry.substring(1);
        if (!visitedTags.add(tag)) return;
        JsonArray values = readJson("data/minecraft/tags/worldgen/biome/" + path(tag) + ".json").getAsJsonArray("values");
        for (JsonElement v : values) {
            addEntry(v.isJsonObject() ? v.getAsJsonObject().get("id").getAsString() : v.getAsString(), out, visitedTags);
        }
    }

    /** The part of a namespaced id after the colon (also the resource path under data/minecraft). */
    private static String path(String id) {
        return id.substring(id.indexOf(':') + 1);
    }

    private static JsonObject readJson(String resource) throws IOException {
        try (InputStream in = WorldgenData.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) throw new IOException("Missing resource " + resource);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
