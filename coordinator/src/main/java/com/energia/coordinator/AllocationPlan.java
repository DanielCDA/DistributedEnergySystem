package com.energia.coordinator;

import java.util.List;
import java.util.Map;

/**
 * Resultado do algoritmo.
 *
 * allocations   as alocacoes propostas
 * residualKw    defice que ficou por cobrir depois das transferencias e das baterias (antes da central)
 * unmetKw       defice que ficou por cobrir depois de tudo: energia nao satisfeita
 */
public record AllocationPlan(
        List<PlannedAllocation> allocations,
        Map<String, Double> residualKw,
        Map<String, Double> unmetKw) {
}