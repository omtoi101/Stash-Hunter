package com.stashhunter.stashhunter.structures;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.function.IntBinaryOperator;
import java.util.function.Predicate;

/** Which structure of a set a start chunk generates, ported from vanilla 26.3. */
public final class StructurePick {
    private StructurePick() {
    }

    /**
     * Port of the selection in {@code ChunkGenerator.createStructures} (lambda per structure set): a single entry is
     * tried directly; otherwise a weighted draw from a {@code setLargeFeatureSeed(seed, chunkX, chunkZ)} random, and an
     * entry that does not generate is removed and the draw repeated. Here "does not generate" is reduced to
     * {@code biomeValid} returning false (vanilla's {@code tryGenerateStructure} → {@code Structure.generate}).
     *
     * @return the picked structure id, empty if no entry is valid
     */
    public static Optional<String> pick(long seed, int chunkX, int chunkZ, List<WeightedStructure> entries,
                                        Predicate<String> biomeValid) {
        if (entries.size() == 1) {
            String id = entries.get(0).id();
            return biomeValid.test(id) ? Optional.of(id) : Optional.empty();
        }
        List<WeightedStructure> remaining = new ArrayList<>(entries);
        Random random = WorldgenRandoms.largeFeature(seed, chunkX, chunkZ);
        int totalWeight = 0;
        for (WeightedStructure entry : remaining) totalWeight += entry.weight();
        while (!remaining.isEmpty()) {
            int roll = random.nextInt(totalWeight);
            int index = 0;
            for (WeightedStructure entry : remaining) {
                roll -= entry.weight();
                if (roll < 0) break;
                index++;
            }
            WeightedStructure chosen = remaining.get(index);
            if (biomeValid.test(chosen.id())) return Optional.of(chosen.id());
            remaining.remove(index);
            totalWeight -= chosen.weight();
        }
        return Optional.empty();
    }

    /**
     * Port of the terrain check in {@code WoodlandMansionStructure} / {@code EndCityStructure.findGenerationPoint}:
     * {@code Structure.getLowestYIn5by5Box(context, chunk.getBlockX(7), chunk.getBlockZ(7), rotation)} with
     * {@code rotation = Rotation.getRandom(context.random())}, the context random being a fresh
     * {@code setLargeFeatureSeed(seed, chunkX, chunkZ)} (nothing draws from it before). The box offset is +5 on both
     * axes, -5 on x for CLOCKWISE_90/CLOCKWISE_180 and -5 on z for CLOCKWISE_180/COUNTERCLOCKWISE_90; the lowest of
     * its four corners counts. All four corners lie inside the start chunk.
     *
     * @param heightAt column height at absolute block x/z, {@link Integer#MIN_VALUE} if unknown (that corner is left
     *                 out)
     * @return the lowest known corner height, empty if no corner is known
     */
    public static OptionalInt lowestStartTerrain(long seed, int chunkX, int chunkZ, IntBinaryOperator heightAt) {
        int rotation = startRotation(seed, chunkX, chunkZ);
        int dx = rotation == 1 || rotation == 2 ? -5 : 5;
        int dz = rotation == 2 || rotation == 3 ? -5 : 5;
        int x = chunkX * 16 + 7;
        int z = chunkZ * 16 + 7;
        int[] heights = {heightAt.applyAsInt(x, z), heightAt.applyAsInt(x, z + dz), heightAt.applyAsInt(x + dx, z),
            heightAt.applyAsInt(x + dx, z + dz)};
        int lowest = Integer.MAX_VALUE;
        boolean known = false;
        for (int h : heights) {
            if (h == Integer.MIN_VALUE) continue;
            known = true;
            lowest = Math.min(lowest, h);
        }
        return known ? OptionalInt.of(lowest) : OptionalInt.empty();
    }

    /**
     * {@code Rotation.getRandom(context.random())} as an ordinal (NONE, CLOCKWISE_90, CLOCKWISE_180,
     * COUNTERCLOCKWISE_90): {@code Util.getRandom} draws {@code nextInt(4)}.
     */
    static int startRotation(long seed, int chunkX, int chunkZ) {
        return WorldgenRandoms.largeFeature(seed, chunkX, chunkZ).nextInt(4);
    }
}
