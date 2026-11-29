package com.stashhunter.stashhunter.structures;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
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
}
