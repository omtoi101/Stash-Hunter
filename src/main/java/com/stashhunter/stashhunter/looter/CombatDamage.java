package com.stashhunter.stashhunter.looter;

import java.util.Set;

/** Decides whether incoming damage pauses the looter: only damage caused by an entity, never environmental. */
public final class CombatDamage {
    private CombatDamage() {}

    private static final Set<String> NEVER = Set.of(
        "minecraft:fall", "minecraft:starve", "minecraft:drown", "minecraft:in_wall", "minecraft:on_fire",
        "minecraft:in_fire", "minecraft:lava", "minecraft:cactus", "minecraft:freeze");

    public static boolean pauses(String damageTypeId, boolean hasCausingEntity) {
        return damageTypeId != null && hasCausingEntity && !NEVER.contains(damageTypeId);
    }
}
