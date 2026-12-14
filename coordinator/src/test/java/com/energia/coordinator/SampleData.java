package com.energia.coordinator;

import com.energia.common.EventEnvelope;
import com.energia.common.EventTypes;
import com.energia.common.Json;
import com.energia.common.NodeSnapshot;
import java.util.List;

/** Fabrica de dados para os testes. */
final class SampleData {

    private SampleData() {
    }

    static NodeSnapshot snapshot(String nodeId, int priority, double productionKw, double consumptionKw) {
        return new NodeSnapshot(nodeId, priority, 12.0, productionKw, consumptionKw, 0.0,
                productionKw - consumptionKw,
                new NodeSnapshot.StorageInfo(0, 0, 0, 0, 0), List.of());
    }

    /** Um evento de telemetria novo (eventId novo) em JSON, como chega do Kafka. */
    static String telemetry(String nodeId, long sequence, NodeSnapshot snapshot) {
        return Json.toJson(EventEnvelope.of(EventTypes.NODE_STATE, nodeId, sequence, Json.toMap(snapshot)));
    }
}
