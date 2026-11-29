package com.stashhunter.stashhunter.structures;

import meteordevelopment.meteorclient.utils.world.Dimension;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * The structures the locator knows, with the horizontal radius around the start chunk's centre, the height range
 * (absolute, or relative to the start's surface) and the height the biome is probed at.
 */
public enum StructureKind {
    VILLAGE("village", ids("village_plains", "village_desert", "village_savanna", "village_snowy", "village_taiga"),
            overworld(), 96, 8, -24, 40, true, null, true, false),
    /** Never filters (its loot lies in chest minecarts) and is never judged: it would only dilute the self-check. */
    MINESHAFT("mineshaft", ids("mineshaft", "mineshaft_mesa"), overworld(), 112, 8, -64, 100, false, null, false, false),
    ANCIENT_CITY("ancient city", ids("ancient_city"), overworld(), 96, 8, -64, 0, false, -27, true, true),
    TRIAL_CHAMBER("trial chamber", ids("trial_chambers"), overworld(), 64, 8, -64, 10, false, -30, true, true),
    /** Always confirmed (vanilla always generates it); its biome is never probed. */
    STRONGHOLD("stronghold", ids("stronghold"), overworld(), 176, 8, -64, 70, false, null, true, false),
    MANSION("mansion", ids("mansion"), overworld(), 96, 8, -8, 40, true, null, true, true),
    OUTPOST("outpost", ids("pillager_outpost"), overworld(), 32, 8, -8, 32, true, null, true, true),
    DESERT_PYRAMID("desert pyramid", ids("desert_pyramid"), overworld(), 16, 8, -20, 15, true, null, true, true),
    JUNGLE_TEMPLE("jungle temple", ids("jungle_pyramid"), overworld(), 16, 8, -8, 15, true, null, true, true),
    SHIPWRECK("shipwreck", ids("shipwreck", "shipwreck_beached"), overworld(), 24, 8, 20, 100, false, null, true, true),
    /** Radius around block (x+9, z+9) of the start chunk, where vanilla places the chest. */
    BURIED_TREASURE("buried treasure", ids("buried_treasure"), overworld(), 8, 9, 30, 80, false, null, true, true),
    IGLOO("igloo", ids("igloo"), overworld(), 16, 8, -16, 8, true, null, true, false),
    OCEAN_RUIN("ocean ruin", ids("ocean_ruin_cold", "ocean_ruin_warm"), overworld(), 24, 8, 20, 80, false, null, true, false),
    /** Probed at the surface in the Overworld; in the Nether the locator probes y 64 like every Nether structure. */
    RUINED_PORTAL("ruined portal", ids("ruined_portal", "ruined_portal_desert", "ruined_portal_jungle",
            "ruined_portal_swamp", "ruined_portal_mountain", "ruined_portal_ocean", "ruined_portal_nether"),
            EnumSet.of(Dimension.Overworld, Dimension.Nether), 24, 8, Integer.MIN_VALUE, Integer.MAX_VALUE, false, null,
            true, true),
    FORTRESS("fortress", ids("fortress"), EnumSet.of(Dimension.Nether), 128, 8, 30, 100, false, 64, true, true),
    BASTION("bastion", ids("bastion_remnant"), EnumSet.of(Dimension.Nether), 64, 8, 20, 120, false, 64, true, true),
    END_CITY("end city", ids("end_city"), EnumSet.of(Dimension.End), 128, 8, 50, 200, false, 64, true, true);

    private static final Map<String, StructureKind> BY_ID = new HashMap<>();

    static {
        for (StructureKind kind : values()) {
            for (String id : kind.ids) BY_ID.put(id, kind);
        }
    }

    private final String label;
    private final List<String> ids;
    private final Set<Dimension> dimensions;
    private final int radius;
    private final int centerOffset;
    private final int minY;
    private final int maxY;
    private final boolean surfaceRelative;
    private final OptionalInt sampleY;
    private final boolean filters;
    private final boolean judged;

    StructureKind(String label, List<String> ids, Set<Dimension> dimensions, int radius, int centerOffset, int minY,
                  int maxY, boolean surfaceRelative, Integer sampleY, boolean filters, boolean judged) {
        this.label = label;
        this.ids = ids;
        this.dimensions = Set.copyOf(dimensions);
        this.radius = radius;
        this.centerOffset = centerOffset;
        this.minY = minY;
        this.maxY = maxY;
        this.surfaceRelative = surfaceRelative;
        this.sampleY = sampleY == null ? OptionalInt.empty() : OptionalInt.of(sampleY);
        this.filters = filters;
        this.judged = judged;
    }

    private static List<String> ids(String... paths) {
        return Arrays.stream(paths).map(path -> "minecraft:" + path).toList();
    }

    private static Set<Dimension> overworld() {
        return EnumSet.of(Dimension.Overworld);
    }

    /** English name for chat and rejection reasons, e.g. "ancient city". */
    public String label() {
        return label;
    }

    public Set<Dimension> dimensions() {
        return dimensions;
    }

    /** Horizontal radius in blocks around the centre (see {@link #centerOffset()}). */
    public int radius() {
        return radius;
    }

    /** Block offset of the centre within the start chunk on both axes: 8 (chunk middle), 9 for buried treasure. */
    public int centerOffset() {
        return centerOffset;
    }

    /** Whether containers inside a confirmed start of this kind are filtered. */
    public boolean filters() {
        return filters;
    }

    /** Whether starts of this kind count for the self-check. */
    public boolean judged() {
        return judged;
    }

    /** Lowest y of the height range; surface-relative kinds add the start's surface. */
    public int minY(int startSurfaceY) {
        return surfaceRelative ? startSurfaceY + minY : minY;
    }

    /** Highest y of the height range; surface-relative kinds add the start's surface. */
    public int maxY(int startSurfaceY) {
        return surfaceRelative ? startSurfaceY + maxY : maxY;
    }

    public boolean inHeightRange(int y, int startSurfaceY) {
        return y >= minY(startSurfaceY) && y <= maxY(startSurfaceY);
    }

    /**
     * Lowest terrain under the start ({@link StructurePick#lowestStartTerrain}) vanilla needs to generate it: 60 for
     * mansions and End cities, empty for every other kind.
     */
    public OptionalInt minStartTerrain() {
        return this == MANSION || this == END_CITY ? OptionalInt.of(60) : OptionalInt.empty();
    }

    /** Height the biome is probed at; empty means the surface. */
    public OptionalInt sampleY() {
        return sampleY;
    }

    /** The kind of a namespaced structure id; empty for structures the locator does not cover. */
    public static Optional<StructureKind> of(String structureId) {
        return Optional.ofNullable(BY_ID.get(structureId));
    }
}
