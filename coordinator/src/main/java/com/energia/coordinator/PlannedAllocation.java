package com.energia.coordinator;

import com.energia.common.AllocationType;

/** Uma alocacao calculada pelo algoritmo (ainda sem identificador nem estado). */
public record PlannedAllocation(AllocationType type, String fromNodeId, String toNodeId, double powerKw) {
}