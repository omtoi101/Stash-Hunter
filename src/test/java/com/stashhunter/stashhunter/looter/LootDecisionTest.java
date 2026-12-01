package com.stashhunter.stashhunter.looter;

import static org.junit.jupiter.api.Assertions.*;

import com.stashhunter.stashhunter.looter.LootDecision.Decision;
import com.stashhunter.stashhunter.looter.LootDecision.LootAction;
import java.util.List;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class LootDecisionTest {
    private static final LootTarget CHEST = new LootTarget(new BlockPos(1, 64, 2), null, false);
    private static final LootTarget SHULKER = new LootTarget(new BlockPos(3, 64, 4), null, true);

    /** Observation with everything false/empty; tweak via with(). */
    private static final class B {
        boolean dead, dim, disc, stranger, combat, toStore, usable, full, invFull, packing, loose, inReach, baritone;
        BlockPos farEnderChest;
        List<LootTarget> targets = List.of();

        LootObservation build() {
            return new LootObservation(dead, dim, disc, stranger, combat, toStore, usable, farEnderChest, full, invFull,
                packing, loose, targets, inReach, baritone);
        }
    }

    private static B obs() { return new B(); }

    @Test void deathAbortsBeforeEverything() {
        B b = obs(); b.dead = true; b.stranger = true; b.toStore = true; b.targets = List.of(CHEST);
        Decision d = LootDecision.next(b.build());
        assertEquals(LootAction.ABORT, d.action());
        assertEquals("You died", d.reason());

        B c = obs(); c.dim = true;
        assertEquals("Dimension changed", LootDecision.next(c.build()).reason());
        B e = obs(); e.disc = true;
        assertEquals("Disconnected", LootDecision.next(e.build()).reason());
        assertEquals(LootAction.ABORT, LootDecision.next(e.build()).action());
    }

    @Test void strangerPausesEvenWithWorkLeft() {
        B b = obs(); b.stranger = true; b.targets = List.of(CHEST); b.inReach = true;
        Decision d = LootDecision.next(b.build());
        assertEquals(LootAction.PAUSE, d.action());
        assertEquals("A player is nearby", d.reason());

        B c = obs(); c.combat = true;
        Decision e = LootDecision.next(c.build());
        assertEquals(LootAction.PAUSE, e.action());
        assertEquals("You took damage", e.reason());
    }

    @Test void storedRightAfterPickingUpAShulker() {
        B b = obs(); b.toStore = true; b.usable = true; b.targets = List.of(CHEST, SHULKER);
        assertEquals(LootAction.STORE, LootDecision.next(b.build()).action());
    }

    @Test void fullEnderChestStopsAndKeepsTheRest() {
        B b = obs(); b.toStore = true; b.full = true; b.usable = true; b.targets = List.of(CHEST);
        Decision d = LootDecision.next(b.build());
        assertEquals(LootAction.STOP, d.action());
        assertEquals("Ender chest full", d.reason());

        B c = obs(); c.toStore = true;
        Decision e = LootDecision.next(c.build());
        assertEquals(LootAction.STOP, e.action());
        assertEquals("No ender chest", e.reason());
    }

    @Test void placedEnderChestOutOfReachWaitsInsteadOfStopping() {
        BlockPos chest = new BlockPos(10, 65, -3);
        B b = obs(); b.toStore = true; b.farEnderChest = chest; b.targets = List.of(CHEST); b.inReach = true;
        Decision d = LootDecision.next(b.build());
        assertEquals(LootAction.WAIT, d.action());
        assertEquals(chest, d.target().pos());
        assertEquals("Walk closer to the ender chest at 10, 65, -3", d.reason());

        // Usable (in reach, in the inventory or Baritone) still stores; full still stops first.
        b.usable = true;
        assertEquals(LootAction.STORE, LootDecision.next(b.build()).action());
        b.full = true;
        assertEquals("Ender chest full", LootDecision.next(b.build()).reason());
    }

    @Test void fullInventoryPacksWhenAShulkerIsFree() {
        B b = obs(); b.invFull = true; b.packing = true; b.targets = List.of(CHEST);
        assertEquals(LootAction.PACK, LootDecision.next(b.build()).action());
    }

    @Test void fullInventoryWithoutShulkerStops() {
        B b = obs(); b.invFull = true; b.targets = List.of(CHEST);
        Decision d = LootDecision.next(b.build());
        assertEquals(LootAction.STOP, d.action());
        assertEquals("No empty shulker box left", d.reason());
    }

    @Test void shulkerTargetIsBrokenNotOpened() {
        B b = obs(); b.inReach = true; b.targets = List.of(SHULKER, CHEST);
        Decision d = LootDecision.next(b.build());
        assertEquals(LootAction.BREAK_SHULKER, d.action());
        assertSame(SHULKER, d.target());

        B c = obs(); c.inReach = true; c.targets = List.of(CHEST);
        assertEquals(LootAction.LOOT_CONTAINER, LootDecision.next(c.build()).action());
        assertSame(CHEST, LootDecision.next(c.build()).target());
    }

    @Test void farTargetWalksWithBaritoneAndWaitsWithout() {
        B b = obs(); b.targets = List.of(CHEST); b.baritone = true;
        Decision w = LootDecision.next(b.build());
        assertEquals(LootAction.WALK, w.action());
        assertSame(CHEST, w.target());

        b.baritone = false;
        Decision d = LootDecision.next(b.build());
        assertEquals(LootAction.WAIT, d.action());
        assertEquals("Walk closer to 1, 64, 2", d.reason());
    }

    @Test void leftoversArePackedAtTheEnd() {
        B b = obs(); b.loose = true; b.packing = true;
        assertEquals(LootAction.PACK, LootDecision.next(b.build()).action());
    }

    @Test void finishWhenNothingIsLeft() {
        assertEquals(LootAction.FINISH, LootDecision.next(obs().build()).action());
        B b = obs(); b.loose = true;
        assertEquals(LootAction.FINISH, LootDecision.next(b.build()).action());
    }
}
