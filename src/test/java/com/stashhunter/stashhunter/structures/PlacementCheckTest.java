package com.stashhunter.stashhunter.structures;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PlacementCheckTest {
    private static PlacementCheck check(int without, int with) {
        PlacementCheck check = new PlacementCheck();
        for (int i = 0; i < without; i++) check.record(false);
        for (int i = 0; i < with; i++) check.record(true);
        return check;
    }

    @Test
    void nineWithoutEvidenceIsNoMismatchYet() {
        PlacementCheck check = check(9, 0);
        assertEquals(9, check.judged());
        assertEquals(0, check.withEvidence());
        assertFalse(check.mismatch());
    }

    @Test
    void tenWithTwoHitsIsAMismatch() {
        PlacementCheck check = check(8, 2);
        assertEquals(10, check.judged());
        assertEquals(2, check.withEvidence());
        assertTrue(check.mismatch());
    }

    @Test
    void exactlyThirtyPercentIsFine() {
        assertFalse(check(7, 3).mismatch());
    }
}
