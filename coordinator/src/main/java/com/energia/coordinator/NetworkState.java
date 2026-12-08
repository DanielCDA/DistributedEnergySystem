package com.energia.coordinator;

import java.util.List;
import java.util.Map;

/** Estado da rede devolvido pela API de monitorizacao. */
public record NetworkState(
        double totalSurplusKw,
        double totalDeficitKw,
        double networkNetKw,
        int availableNodes,
        List<NodeState> nodes,
        Map<String, Long> metrics) {

    public record NodeState(
            String nodeId,
            String status,
            int nodePriority,
            double productionKw,
            double consumptionKw,
            double netKw,
            String classification,
            double surplusKw,
            double deficitKw,
            double storedKwh,
            double capacityKwh,
            long lastSeenMsAgo,
            int deviceCount) {
    }
}
