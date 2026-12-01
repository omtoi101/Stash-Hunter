package com.stashhunter.stashhunter.structures;

/** Where a world seed came from, in the order it is trusted: manual, then SeedCracker X, then singleplayer. */
public enum SeedSource {
    MANUAL("manual"),
    SEEDCRACKER("SeedCracker X"),
    SINGLEPLAYER("singleplayer");

    private final String label;

    SeedSource(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
