package com.stashhunter.stashhunter.structures;

import java.util.List;

/** A vanilla structure set, name e.g. minecraft:villages. */
public record StructureSet(String name, Placement placement, List<WeightedStructure> structures) {
}
