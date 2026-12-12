package com.energia.coordinator;

import com.energia.common.CentralGrant;
import com.energia.common.EventEnvelope;
import com.energia.common.EventTypes;
import com.energia.common.Json;
import com.energia.common.Sim;
import com.energia.common.Topics;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Le as respostas da central (o topico energy.central tambem leva os pedidos, que sao ignorados aqui). */
@Component
public class CentralResponseListener {

    private final OperationLogService operations;
    private final CentralLedger ledger;

    public CentralResponseListener(OperationLogService operations, CentralLedger ledger) {
        this.operations = operations;
        this.ledger = ledger;
    }

    @KafkaListener(topics = Topics.CENTRAL, groupId = "coordinator-central")
    public void onMessage(String json) {
        EventEnvelope event = Json.fromJson(json, EventEnvelope.class);
        if (!EventTypes.CENTRAL_RESPONSE.equals(event.eventType())) {
            return;
        }
        CentralGrant grant = Json.convert(event.payload(), CentralGrant.class);

        // Um tick dura 1 hora simulada, por isso kWh e kW tem o mesmo valor numerico
        ledger.recordGrant(grant.nodeId(), grant.requestedKwh() / Sim.TICK_HOURS, grant.grantedKwh() / Sim.TICK_HOURS);

        operations.log("CENTRAL_GRANT", grant.nodeId(),
                "pedido " + grant.requestId() + ": pedidos " + grant.requestedKwh() + " kWh, concedidos "
                        + grant.grantedKwh() + " kWh (producao " + grant.fromProductionKwh()
                        + ", reserva " + grant.fromStorageKwh() + "), nao satisfeitos " + grant.unmetKwh() + " kWh");
    }
}