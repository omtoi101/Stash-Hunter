package com.stashhunter.stashhunter.structures;

public record ResolvedSeed(long seed, SeedSource source) {
    // A record prints all fields; the seed must never end up in a log line by accident.
    @Override
    public String toString() {
        return "ResolvedSeed[source=" + source.label() + "]";
    }
}
