package com.stashhunter.stashhunter.structures;

/** Self-check of the seed placement: how many judged structure starts showed loot evidence. */
public final class PlacementCheck {
    public static final int MIN_JUDGED = 10;
    public static final double MIN_RATE = 0.30;

    private int judged;
    private int withEvidence;

    public void record(boolean evidence) {
        judged++;
        if (evidence) withEvidence++;
    }

    public int judged() {
        return judged;
    }

    public int withEvidence() {
        return withEvidence;
    }

    /** Enough starts judged and too few of them with evidence: the seed does not match this server. */
    public boolean mismatch() {
        return judged >= MIN_JUDGED && withEvidence < MIN_RATE * judged;
    }
}
