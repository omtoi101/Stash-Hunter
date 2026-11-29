package com.stashhunter.stashhunter.structures;

/** Where a structure set may start: spread randomly across a grid or on rings. */
public sealed interface Placement permits RandomSpread, ConcentricRings {
}
