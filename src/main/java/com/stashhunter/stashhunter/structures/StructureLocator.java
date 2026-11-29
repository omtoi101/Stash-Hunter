package com.stashhunter.stashhunter.structures;

import meteordevelopment.meteorclient.utils.world.Dimension;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.LongPredicate;

/**
 * Vanilla structure starts of one world seed. A random-spread start counts as confirmed once its chunk was seen and
 * the structure picked for it fits the chunk's biome (and, for mansions and End cities, its terrain height);
 * strongholds are always confirmed. Chunk positions as
 * {@link ChunkPos#pack}.
 */
public final class StructureLocator {
    /** Loot evidence (a container that is no dungeon chest; fortresses also a spawner) inside a box. */
    public interface EvidenceSource {
        boolean hasEvidence(StructureKind kind, BlockPos min, BlockPos max);
    }

    static final int MAX_SEEN_PER_DIMENSION = 65_536;
    static final int MAX_REGIONS_PER_SET = 16_384;
    private static final long NO_START = Long.MIN_VALUE;

    private final long seed;
    private final WorldgenData data;
    private final List<SpreadSet> spreadSets = new ArrayList<>();
    private final Map<String, SpreadSet> spreadByName = new HashMap<>();
    private final List<Long> strongholds = new ArrayList<>();
    private final Map<Dimension, Map<StartKey, Seen>> seen = new EnumMap<>(Dimension.class);
    private final PlacementCheck check = new PlacementCheck();
    private BiPredicate<Dimension, Long> oldGeneration = (dim, chunk) -> false;
    private boolean mismatchReported;

    public StructureLocator(long seed, WorldgenData data) {
        this.seed = seed;
        this.data = data;
        for (StructureSet set : data.sets()) {
            List<StructureKind> kinds = new ArrayList<>();
            for (WeightedStructure structure : set.structures()) StructureKind.of(structure.id()).ifPresent(kinds::add);
            if (kinds.isEmpty()) continue;
            switch (set.placement()) {
                case RandomSpread spread -> {
                    SpreadSet s = new SpreadSet(spreadSets.size(), spread, set.structures(), kinds);
                    spreadSets.add(s);
                    spreadByName.put(set.name(), s);
                }
                case ConcentricRings rings -> {
                    if (kinds.contains(StructureKind.STRONGHOLD)) strongholds.addAll(RingPlacement.positions(seed, rings));
                }
            }
        }
    }

    /** Which start chunks NewerNewChunks knows as old generation (pre-1.18); those never filter. */
    public synchronized void setOldGeneration(BiPredicate<Dimension, Long> oldGeneration) {
        this.oldGeneration = oldGeneration == null ? (dim, chunk) -> false : oldGeneration;
    }

    /** Records whether a seen chunk is a confirmed start of each set of its dimension, and with which structure. */
    public synchronized void chunkSeen(Dimension dim, int chunkX, int chunkZ, BiomeSampler biomes) {
        long chunk = ChunkPos.pack(chunkX, chunkZ);
        Map<StartKey, Seen> starts = seen.computeIfAbsent(dim, d -> new Bounded<>(MAX_SEEN_PER_DIMENSION, false));
        Integer surface = null;
        for (SpreadSet s : spreadSets) {
            if (!s.dimensions.contains(dim) || startAt(s, chunkX, chunkZ) != chunk) continue;
            StartKey key = new StartKey(s.index, chunk);
            if (starts.containsKey(key)) continue;
            if (surface == null) surface = biomes.surfaceY();
            int surfaceY = surface;
            Optional<String> picked = StructurePick.pick(seed, chunkX, chunkZ, s.structures, id -> {
                Optional<StructureKind> kind = StructureKind.of(id);
                return kind.isPresent() && kind.get().dimensions().contains(dim)
                        && data.biomesOf(id).contains(biomes.biomeAt(probeY(kind.get(), dim, surfaceY)))
                        && terrainAllows(kind.get(), chunkX, chunkZ, biomes);
            });
            starts.put(key, new Seen(picked.flatMap(StructureKind::of).orElse(null), surfaceY));
        }
    }

    /** The first confirmed, filtering, not old start whose radius and height range contain pos. */
    public synchronized Optional<StructureHit> structureAt(Dimension dim, BlockPos pos) {
        Map<StartKey, Seen> starts = seen.getOrDefault(dim, Map.of());
        for (SpreadSet s : spreadSets) {
            if (!s.filters || !s.dimensions.contains(dim)) continue;
            for (long start : startsNear(s, pos)) {
                Seen e = starts.get(new StartKey(s.index, start));
                if (e == null || e.kind == null || !e.kind.filters()) continue;
                if (contains(e.kind, start, e.surfaceY, pos) && !oldGeneration.test(dim, start)) {
                    return Optional.of(new StructureHit(e.kind, start));
                }
            }
        }
        if (dim == Dimension.Overworld) {
            for (long ring : strongholds) {
                if (contains(StructureKind.STRONGHOLD, ring, 0, pos) && !oldGeneration.test(dim, ring)) {
                    return Optional.of(new StructureHit(StructureKind.STRONGHOLD, ring));
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Whether a start of a filtering set of this dimension, whose largest radius reaches pos, was never seen. Sets
     * that never filter (mineshafts) are left out: an unseen mineshaft can never filter pos.
     */
    public synchronized boolean hasOpenCandidateNear(Dimension dim, BlockPos pos) {
        Map<StartKey, Seen> starts = seen.getOrDefault(dim, Map.of());
        for (SpreadSet s : spreadSets) {
            if (!s.filters || !s.dimensions.contains(dim)) continue;
            for (long start : startsNear(s, pos)) {
                if (within(start, pos, s.reach, s.centerOffset) && !starts.containsKey(new StartKey(s.index, start))) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Judges every confirmed, not yet judged, not old start of a judged kind once all chunks overlapping its evidence
     * box (the kind's radius around its centre, its height range) are scanned.
     *
     * @return true if this call made {@link PlacementCheck#mismatch()} true for the first time
     */
    public synchronized boolean judge(Dimension dim, LongPredicate chunkScanned, EvidenceSource evidence) {
        Map<StartKey, Seen> starts = seen.get(dim);
        if (starts == null) return false;
        for (Map.Entry<StartKey, Seen> entry : starts.entrySet()) {
            Seen e = entry.getValue();
            long start = entry.getKey().chunk();
            if (e.kind == null || !e.kind.judged() || e.judged || oldGeneration.test(dim, start)) continue;
            BlockPos min = areaMin(dim, e, start);
            BlockPos max = areaMax(dim, e, start);
            if (!areaScanned(min, max, chunkScanned)) continue;
            e.judged = true;
            check.record(evidence.hasEvidence(e.kind, min, max));
        }
        if (!mismatchReported && check.mismatch()) {
            mismatchReported = true;
            return true;
        }
        return false;
    }

    public synchronized PlacementCheck check() {
        return check;
    }

    /** Whether the chunk is a start of the named random-spread set (biomes not checked); for tests. */
    synchronized boolean isStart(String setName, int chunkX, int chunkZ) {
        SpreadSet s = spreadByName.get(setName);
        return s != null && startAt(s, chunkX, chunkZ) == ChunkPos.pack(chunkX, chunkZ);
    }

    /** False if the kind needs a minimum terrain and the known corners of its start box lie below it. */
    private boolean terrainAllows(StructureKind kind, int chunkX, int chunkZ, BiomeSampler biomes) {
        OptionalInt min = kind.minStartTerrain();
        if (min.isEmpty()) return true;
        OptionalInt lowest = StructurePick.lowestStartTerrain(seed, chunkX, chunkZ, biomes::heightAt);
        return lowest.isEmpty() || lowest.getAsInt() >= min.getAsInt();
    }

    private static int probeY(StructureKind kind, Dimension dim, int surfaceY) {
        return kind.sampleY().orElse(dim == Dimension.Overworld ? surfaceY : 64);
    }

    private static boolean contains(StructureKind kind, long start, int surfaceY, BlockPos pos) {
        return within(start, pos, kind.radius(), kind.centerOffset()) && kind.inHeightRange(pos.getY(), surfaceY);
    }

    private static boolean within(long start, BlockPos pos, int radius, int centerOffset) {
        long dx = pos.getX() - (ChunkPos.getX(start) * 16L + centerOffset);
        long dz = pos.getZ() - (ChunkPos.getZ(start) * 16L + centerOffset);
        return dx * dx + dz * dz <= (long) radius * radius;
    }

    /** Whether every chunk overlapping the evidence box (horizontally) was scanned. */
    private static boolean areaScanned(BlockPos min, BlockPos max, LongPredicate chunkScanned) {
        for (int x = Math.floorDiv(min.getX(), 16); x <= Math.floorDiv(max.getX(), 16); x++) {
            for (int z = Math.floorDiv(min.getZ(), 16); z <= Math.floorDiv(max.getZ(), 16); z++) {
                if (!chunkScanned.test(ChunkPos.pack(x, z))) return false;
            }
        }
        return true;
    }

    /** Evidence box: the kind's radius around its centre and its height range, clamped to the world height. */
    private static BlockPos areaMin(Dimension dim, Seen e, long start) {
        return new BlockPos(ChunkPos.getX(start) * 16 + e.kind.centerOffset() - e.kind.radius(),
                Math.max(e.kind.minY(e.surfaceY), dim == Dimension.Overworld ? -64 : 0),
                ChunkPos.getZ(start) * 16 + e.kind.centerOffset() - e.kind.radius());
    }

    private static BlockPos areaMax(Dimension dim, Seen e, long start) {
        return new BlockPos(ChunkPos.getX(start) * 16 + e.kind.centerOffset() + e.kind.radius(),
                Math.min(e.kind.maxY(e.surfaceY), dim == Dimension.Overworld ? 319 : 255),
                ChunkPos.getZ(start) * 16 + e.kind.centerOffset() + e.kind.radius());
    }

    /** Starts of the set in every region a radius of {@code s.reach} around pos can touch. */
    private List<Long> startsNear(SpreadSet s, BlockPos pos) {
        int spacing = s.placement.spacing();
        int minRegionX = Math.floorDiv(Math.floorDiv(pos.getX() - s.reach - 16, 16), spacing);
        int maxRegionX = Math.floorDiv(Math.floorDiv(pos.getX() + s.reach, 16), spacing);
        int minRegionZ = Math.floorDiv(Math.floorDiv(pos.getZ() - s.reach - 16, 16), spacing);
        int maxRegionZ = Math.floorDiv(Math.floorDiv(pos.getZ() + s.reach, 16), spacing);
        List<Long> result = new ArrayList<>(4);
        for (int rx = minRegionX; rx <= maxRegionX; rx++) {
            for (int rz = minRegionZ; rz <= maxRegionZ; rz++) {
                long start = startInRegion(s, rx, rz);
                if (start != NO_START) result.add(start);
            }
        }
        return result;
    }

    private long startAt(SpreadSet s, int chunkX, int chunkZ) {
        int spacing = s.placement.spacing();
        return startInRegion(s, Math.floorDiv(chunkX, spacing), Math.floorDiv(chunkZ, spacing));
    }

    /** The region's start chunk, or {@link #NO_START}; cached per set so that only new regions cost time. */
    private long startInRegion(SpreadSet s, int regionX, int regionZ) {
        long key = ChunkPos.pack(regionX, regionZ);
        Long cached = s.regions.get(key);
        if (cached != null) return cached;
        long start = computeStart(s, regionX, regionZ);
        s.regions.put(key, start);
        return start;
    }

    /**
     * Same result as {@link SpreadPlacement#isStart} for the region's potential chunk, but the exclusion zone looks
     * up the other set's starts through the region cache instead of up to 441 isStart calls. A region holds at most
     * one start, so checking the other set's starts in the regions covering the zone is equivalent. An exclusion set
     * outside the locator's sets is ignored.
     */
    private long computeStart(SpreadSet s, int regionX, int regionZ) {
        RandomSpread p = s.placement;
        long potential = SpreadPlacement.potentialStart(seed, p, regionX * p.spacing(), regionZ * p.spacing());
        int x = ChunkPos.getX(potential);
        int z = ChunkPos.getZ(potential);
        if (!SpreadPlacement.passesFrequency(seed, p, x, z)) return NO_START;
        SpreadSet other = p.exclusionSet() == null ? null : spreadByName.get(p.exclusionSet());
        if (other != null && other != s) {
            int range = p.exclusionChunks();
            int spacing = other.placement.spacing();
            for (int rx = Math.floorDiv(x - range, spacing); rx <= Math.floorDiv(x + range, spacing); rx++) {
                for (int rz = Math.floorDiv(z - range, spacing); rz <= Math.floorDiv(z + range, spacing); rz++) {
                    long o = startInRegion(other, rx, rz);
                    if (o != NO_START && Math.abs(ChunkPos.getX(o) - x) <= range
                            && Math.abs(ChunkPos.getZ(o) - z) <= range) {
                        return NO_START;
                    }
                }
            }
        }
        return potential;
    }

    private record StartKey(int set, long chunk) {
    }

    /** What chunkSeen found: kind null means "no start" (no structure of the set fits the biome). */
    private static final class Seen {
        final StructureKind kind;
        final int surfaceY;
        boolean judged;

        Seen(StructureKind kind, int surfaceY) {
            this.kind = kind;
            this.surfaceY = surfaceY;
        }
    }

    private static final class SpreadSet {
        final int index;
        final RandomSpread placement;
        final List<WeightedStructure> structures;
        final Set<Dimension> dimensions = EnumSet.noneOf(Dimension.class);
        final int reach;
        final int centerOffset;
        final boolean filters;
        final Map<Long, Long> regions = new Bounded<>(MAX_REGIONS_PER_SET, true);

        SpreadSet(int index, RandomSpread placement, List<WeightedStructure> structures, List<StructureKind> kinds) {
            this.index = index;
            this.placement = placement;
            this.structures = structures;
            int maxRadius = 0;
            boolean anyFilters = false;
            for (StructureKind kind : kinds) {
                dimensions.addAll(kind.dimensions());
                maxRadius = Math.max(maxRadius, kind.radius());
                anyFilters |= kind.filters();
            }
            this.reach = maxRadius;
            this.centerOffset = kinds.get(0).centerOffset();
            this.filters = anyFilters;
        }
    }

    /** LinkedHashMap that drops its eldest entry beyond a size limit (LRU when accessOrder). */
    private static final class Bounded<K, V> extends LinkedHashMap<K, V> {
        private final int limit;

        Bounded(int limit, boolean accessOrder) {
            super(16, 0.75f, accessOrder);
            this.limit = limit;
        }

        @Override
        protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
            return size() > limit;
        }
    }
}
