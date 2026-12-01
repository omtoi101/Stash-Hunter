package com.stashhunter.stashhunter.signals;

import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.Map;

/**
 * One cluster after structure filtering.
 *
 * @param signals          all remaining signals; removed containers are not included; empty when every
 *                         container was filtered (the candidate then only carries the diagnosis)
 * @param keptContainers   CONTAINER-category positions that survived the filter (never STRONG kinds)
 * @param containerShapeOk hasStashShape on keptContainers plus STRONG positions
 * @param filtered         removed containers per reason
 * @param seedStructures   containers removed by the seed filter, per structure label
 */
public record Candidate(BlockPos center, List<Signal> signals, List<BlockPos> keptContainers,
                        boolean containerShapeOk, Map<Rejection, Integer> filtered, Map<String, Integer> seedStructures) {
}
