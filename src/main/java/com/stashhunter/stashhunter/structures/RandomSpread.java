package com.stashhunter.stashhunter.structures;

/** Vanilla random_spread placement; exclusionSet is null without an exclusion zone. */
public record RandomSpread(int spacing, int separation, int salt, boolean triangular, float frequency,
                    FrequencyReduction reduction, String exclusionSet, int exclusionChunks) implements Placement {
}
