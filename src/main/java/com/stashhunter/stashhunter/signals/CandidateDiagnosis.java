package com.stashhunter.stashhunter.signals;

import java.util.ArrayList;
import java.util.List;

/** Which rejections a candidate is diagnosed with. */
public final class CandidateDiagnosis {
    /** One diagnosis; detail is the seed structure label for {@link Rejection#STRUCTURE_SEED}, otherwise null. */
    public record Entry(Rejection reason, String detail) {
    }

    private CandidateDiagnosis() {
    }

    /** The filter reasons of a candidate; structure (seed) once per structure label. */
    public static List<Entry> filterReasons(Candidate candidate) {
        List<Entry> result = new ArrayList<>();
        for (Rejection reason : candidate.filtered().keySet()) {
            if (reason == Rejection.STRUCTURE_SEED && !candidate.seedStructures().isEmpty()) {
                for (String label : candidate.seedStructures().keySet()) result.add(new Entry(reason, label));
            } else {
                result.add(new Entry(reason, null));
            }
        }
        return result;
    }

    /**
     * Whether a candidate without a report is a low-score rejection: it scored something or lost containers to a
     * filter. A fully filtered candidate (no signals left) only counts its filter reasons.
     */
    public static boolean lowScore(Candidate candidate, Verdict verdict) {
        if (candidate.signals().isEmpty() || verdict.tier() != Tier.NONE) return false;
        return !candidate.filtered().isEmpty() || verdict.score() > 0;
    }
}
