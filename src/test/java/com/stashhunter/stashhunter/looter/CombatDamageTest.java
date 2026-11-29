package com.stashhunter.stashhunter.looter;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class CombatDamageTest {
    @Test void fallDamageDoesNotPause() { assertFalse(CombatDamage.pauses("minecraft:fall", false)); }
    @Test void playerAttackPauses() { assertTrue(CombatDamage.pauses("minecraft:player_attack", true)); }
    @Test void lavaNeverPausesEvenWithEntity() { assertFalse(CombatDamage.pauses("minecraft:lava", true)); }
    @Test void environmentalTypesNeverPause() {
        for (String t : new String[] {"starve", "drown", "in_wall", "on_fire", "in_fire", "cactus", "freeze"})
            assertFalse(CombatDamage.pauses("minecraft:" + t, true), t);
    }
    @Test void nullTypeDoesNotPause() { assertFalse(CombatDamage.pauses(null, true)); }
    @Test void damageWithoutEntityDoesNotPause() { assertFalse(CombatDamage.pauses("minecraft:player_attack", false)); }
}
