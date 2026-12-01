package com.stashhunter.stashhunter.looter;

import net.minecraft.core.BlockPos;

/** Pure per-tick decision: the first matching rule wins. */
public final class LootDecision {
    private LootDecision() {}

    public enum LootAction { ABORT, PAUSE, STOP, STORE, PACK, BREAK_SHULKER, LOOT_CONTAINER, WALK, WAIT, FINISH }

    public record Decision(LootAction action, LootTarget target, String reason) {}

    private static Decision of(LootAction a, String reason) { return new Decision(a, null, reason); }

    public static Decision next(LootObservation o) {
        if (o.dead()) return of(LootAction.ABORT, "You died");
        if (o.dimensionChanged()) return of(LootAction.ABORT, "Dimension changed");
        if (o.disconnected()) return of(LootAction.ABORT, "Disconnected");

        if (o.strangerNear()) return of(LootAction.PAUSE, "A player is nearby");
        if (o.combatDamage()) return of(LootAction.PAUSE, "You took damage");

        if (o.shulkerToStore()) {
            if (o.enderChestFull()) return of(LootAction.STOP, "Ender chest full");
            if (o.enderChestUsable()) return of(LootAction.STORE, null);
            BlockPos far = o.enderChestOutOfReach();
            if (far != null) {
                return new Decision(LootAction.WAIT, new LootTarget(far, null, false),
                    "Walk closer to the ender chest at " + far.getX() + ", " + far.getY() + ", " + far.getZ());
            }
            return of(LootAction.STOP, "No ender chest");
        }

        if (o.inventoryFull()) {
            if (o.packingShulker()) return of(LootAction.PACK, null);
            return of(LootAction.STOP, "No empty shulker box left");
        }

        if (!o.targets().isEmpty()) {
            LootTarget t = o.targets().get(0);
            if (!o.nextInReach()) {
                if (o.baritone()) return new Decision(LootAction.WALK, t, null);
                return new Decision(LootAction.WAIT, t,
                    "Walk closer to " + t.pos().getX() + ", " + t.pos().getY() + ", " + t.pos().getZ());
            }
            return new Decision(t.shulker() ? LootAction.BREAK_SHULKER : LootAction.LOOT_CONTAINER, t, null);
        }

        if (o.lootedLooseItems() && o.packingShulker()) return of(LootAction.PACK, null);
        return of(LootAction.FINISH, null);
    }
}
