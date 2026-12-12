package com.energia.coordinator;

import java.util.List;
import java.util.Map;

/** O plano actual, tal como a API o mostra. */
public record PlanView(
        long planVersion,
        String status,
        List<String> participants,
        List<String> confirmedBy,
        List<PlannedAllocation> allocations,
        Map<String, Double> residualKw,
        Map<String, Double> unmetKw) {
}
