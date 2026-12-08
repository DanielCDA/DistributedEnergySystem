package com.energia.coordinator;

import com.energia.common.CentralGrant;
import com.energia.common.EventEnvelope;
import com.energia.common.EventTypes;
import com.energia.common.Json;
import com.energia.common.Topics;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Le as respostas da central (o topico energy.central tambem leva os pedidos, que sao ignorados aqui). */
@Component
public class CentralResponseListener {

    private final OperationLogService operations;

    public CentralResponseListener(OperationLogService operations) {
        this.operations = operations;
    }

    @KafkaListener(topics = Topics.CENTRAL, groupId = "coordinator-central")
    public void onMessage(String json) {
        EventEnvelope event = Json.fromJson(json, EventEnvelope.class);
        if (!EventTypes.CENTRAL_RESPONSE.equals(event.eventType())) {
            return;
        }
        CentralGrant grant = Json.convert(event.payload(), CentralGrant.class);
        operations.log("CENTRAL_GRANT", grant.nodeId(),
                "pedido " + grant.requestId() + ": pedidos " + grant.requestedKwh() + " kWh, concedidos "
                        + grant.grantedKwh() + " kWh (producao " + grant.fromProductionKwh()
                        + ", reserva " + grant.fromStorageKwh() + "), nao satisfeitos " + grant.unmetKwh() + " kWh");
    }
}
