package com.scally.serverutils.activity;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The recorded outcome of one closed monthly period: who won it (everyone tied at the top,
 * empty if nobody scored), the winning score, and a full snapshot of every player's points
 * that month, kept so past months can be looked back on.
 */
public record MonthlyResult(List<UUID> winners, int winningPoints, Map<UUID, Integer> standings) {

    public MonthlyResult {
        winners = List.copyOf(winners);
        standings = Map.copyOf(standings);
    }
}
