package com.stashhunter.stashhunter.utils;

import net.minecraft.core.BlockPos;

/**
 * Follows one click on a container until its menu is open and filled. A new menu has stateId 0
 * until the server sent its contents, so it counts as open only after that. Pure: the menu type is
 * generic, so this runs without Minecraft. Client thread only.
 */
public final class OpenTracker<M> {
    /** A clicked container whose menu is open and filled. */
    public record Opened<M>(M menu, BlockPos pos, boolean auto) {}

    private final int timeoutTicks;
    private BlockPos pos;
    private boolean auto;
    private int since;

    public OpenTracker(int timeoutTicks) {
        this.timeoutTicks = timeoutTicks;
    }

    /** A click on a container; replaces an earlier click that hasn't opened yet. */
    public void clicked(BlockPos pos, boolean auto, int tick) {
        this.pos = pos.immutable();
        this.auto = auto;
        this.since = tick;
    }

    /** Whether a click is still waiting for its menu. */
    public boolean pending() {
        return pos != null;
    }

    /** Forgets the pending click. */
    public void clear() {
        pos = null;
    }

    /**
     * The opened container once, as soon as a storage menu with contents is open after a click; null
     * otherwise. A click without a menu after timeoutTicks is given up.
     */
    public Opened<M> poll(int tick, M openMenu, boolean storageMenu, int stateId) {
        if (pos == null) return null;
        if (storageMenu && stateId != 0) {
            Opened<M> opened = new Opened<>(openMenu, pos, auto);
            pos = null;
            return opened;
        }
        if (tick - since > timeoutTicks) pos = null;
        return null;
    }
}
