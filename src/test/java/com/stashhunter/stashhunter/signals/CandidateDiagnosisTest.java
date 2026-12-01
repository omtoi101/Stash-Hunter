package com.stashhunter.stashhunter.signals;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class CandidateDiagnosisTest {
    private static final BlockPos CENTER = new BlockPos(0, 64, 0);
    private static final List<Signal> ONE_CHEST = List.of(new Signal(CENTER, SignalKind.CHEST));

    private static Candidate candidate(List<Signal> signals, Map<Rejection, Integer> filtered, Map<String, Integer> seed) {
        return new Candidate(CENTER, signals, List.of(), false, filtered, seed);
    }

    @Test
    void seedRejectionIsSplitPerStructureLabel() {
        Map<Rejection, Integer> filtered = new LinkedHashMap<>();
        filtered.put(Rejection.STRUCTURE_SEED, 3);
        filtered.put(Rejection.STRUCTURE_SHAPE, 1);
        Map<String, Integer> seed = new LinkedHashMap<>();
        seed.put("village", 2);
        seed.put("shipwreck", 1);

        assertEquals(List.of(new CandidateDiagnosis.Entry(Rejection.STRUCTURE_SEED, "village"),
                        new CandidateDiagnosis.Entry(Rejection.STRUCTURE_SEED, "shipwreck"),
                        new CandidateDiagnosis.Entry(Rejection.STRUCTURE_SHAPE, null)),
                CandidateDiagnosis.filterReasons(candidate(ONE_CHEST, filtered, seed)));
    }

    @Test
    void otherReasonsHaveNoDetail() {
        assertEquals(List.of(new CandidateDiagnosis.Entry(Rejection.STRUCTURE_SPAWNER, null)),
                CandidateDiagnosis.filterReasons(candidate(ONE_CHEST, Map.of(Rejection.STRUCTURE_SPAWNER, 2), Map.of())));
    }

    @Test
    void fullyFilteredCandidateIsNoLowScore() {
        Candidate fullyFiltered = candidate(List.of(), Map.of(Rejection.STRUCTURE_SEED, 4), Map.of("fortress", 4));
        assertFalse(CandidateDiagnosis.lowScore(fullyFiltered, new Verdict(Tier.NONE, 0, false)));
    }

    @Test
    void partlyFilteredOrScoringCandidateIsLowScore() {
        assertTrue(CandidateDiagnosis.lowScore(candidate(ONE_CHEST, Map.of(Rejection.STRUCTURE_SHAPE, 1), Map.of()),
                new Verdict(Tier.NONE, 0, false)));
        assertTrue(CandidateDiagnosis.lowScore(candidate(ONE_CHEST, Map.of(), Map.of()), new Verdict(Tier.NONE, 2, false)));
    }

    @Test
    void reportedOrEmptyCandidateIsNoLowScore() {
        assertFalse(CandidateDiagnosis.lowScore(candidate(ONE_CHEST, Map.of(), Map.of()), new Verdict(Tier.NONE, 0, false)));
        assertFalse(CandidateDiagnosis.lowScore(candidate(ONE_CHEST, Map.of(Rejection.STRUCTURE_SHAPE, 1), Map.of()),
                new Verdict(Tier.HINT, 5, false)));
    }
}
