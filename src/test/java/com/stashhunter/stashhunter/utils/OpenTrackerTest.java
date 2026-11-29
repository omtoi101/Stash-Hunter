package com.stashhunter.stashhunter.utils;

import com.stashhunter.stashhunter.utils.OpenTracker.Opened;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OpenTrackerTest {
    private static final BlockPos POS = new BlockPos(1, 2, 3);

    @Test
    void menuIsTakenOnlyAfterContents() {
        OpenTracker<String> tracker = new OpenTracker<>(40);
        tracker.clicked(POS, true, 0);
        assertNull(tracker.poll(1, "m", true, 0)); // content packet not here yet
        assertEquals(new Opened<>("m", POS, true), tracker.poll(2, "m", true, 3));
    }

    @Test
    void clickExpiresAfterTimeout() {
        OpenTracker<String> tracker = new OpenTracker<>(40);
        tracker.clicked(POS, true, 0);
        assertNull(tracker.poll(40, null, false, 0));
        assertTrue(tracker.pending());
        assertNull(tracker.poll(41, null, false, 0));
        assertFalse(tracker.pending());
    }

    @Test
    void nonStorageMenuIsIgnored() {
        OpenTracker<String> tracker = new OpenTracker<>(40);
        tracker.clicked(POS, true, 0);
        assertNull(tracker.poll(1, "furnace", false, 5));
        assertTrue(tracker.pending());
    }

    @Test
    void openedIsReportedOnce() {
        OpenTracker<String> tracker = new OpenTracker<>(40);
        tracker.clicked(POS, true, 0);
        assertNotNull(tracker.poll(1, "m", true, 3));
        assertFalse(tracker.pending());
        assertNull(tracker.poll(2, "m", true, 3));
    }

    @Test
    void playerClickIsNotAuto() {
        OpenTracker<String> tracker = new OpenTracker<>(40);
        tracker.clicked(POS, false, 0);
        assertFalse(tracker.poll(1, "m", true, 1).auto());
    }

    @Test
    void newClickReplacesThePendingOne() {
        OpenTracker<String> tracker = new OpenTracker<>(40);
        BlockPos other = new BlockPos(9, 9, 9);
        tracker.clicked(POS, true, 0);
        tracker.clicked(other, false, 30);
        assertEquals(new Opened<>("m", other, false), tracker.poll(60, "m", true, 1));
    }

    @Test
    void clearDropsThePendingClick() {
        OpenTracker<String> tracker = new OpenTracker<>(40);
        tracker.clicked(POS, true, 0);
        tracker.clear();
        assertFalse(tracker.pending());
        assertNull(tracker.poll(1, "m", true, 3));
    }
}
