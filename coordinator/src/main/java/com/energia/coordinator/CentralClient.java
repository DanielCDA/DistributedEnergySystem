package com.energia.coordinator;

import com.energia.common.CentralRequest;
import com.energia.common.EventTypes;
import com.energia.common.Json;
import com.energia.common.Sim;
import com.energia.common.Topics;
import org.springframework.stereotype.Component;
import java.util.UUID;

/** Pede energia a Production and Reserve Central. O pedido leva um requestId, para a central ser idempotente. */
@Component
public class CentralClient {

    private final CoordinatorPublisher publisher;
    private final OperationLogService operations;

    public CentralClient(CoordinatorPublisher publisher, OperationLogService operations) {
        this.publisher = publisher;
        this.operations = operations;
    }

    /** Pedido com identificador novo (usado nos testes manuais). */
    public String request(String nodeId, double requestedKwh) {
        String requestId = UUID.randomUUID().toString();
        request(nodeId, requestedKwh, requestId);
        return requestId;
    }

    /** Pedido com identificador escolhido por quem chama: o mesmo identificador da sempre a mesma resposta. */
    public void request(String nodeId, double requestedKwh, String requestId) {
        CentralRequest request = new CentralRequest(requestId, nodeId, requestedKwh);
        publisher.publish(Topics.CENTRAL, requestId, EventTypes.CENTRAL_REQUEST, Json.toMap(request), requestId);
        operations.log("CENTRAL_REQUEST", nodeId,
                "pedido " + requestId + " de " + Sim.round3(requestedKwh) + " kWh a central");
    }
}