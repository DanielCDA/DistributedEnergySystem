package com.energia.consumernode;

import com.energia.common.EventEnvelope;
import com.energia.common.EventTypes;
import com.energia.common.Json;
import com.energia.common.PlanConfirmation;
import com.energia.common.PlanProposal;
import com.energia.common.Topics;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Le as propostas do Coordinator. Cada no tem o seu proprio grupo de consumidores (node-<id>),
 * por isso todos os nos recebem todas as mensagens do topico; cada um fica so com as que lhe dizem respeito.
 */
@Component
public class PlanListener {

    private final NodeControl control;
    private final NodePublisher publisher;
    private final String nodeId;

    public PlanListener(NodeControl control, NodePublisher publisher, @Value("${energia.node-id}") String nodeId) {
        this.control = control;
        this.publisher = publisher;
        this.nodeId = nodeId;
    }

    @KafkaListener(topics = Topics.ALLOCATION, groupId = "node-${energia.node-id}")
    public void onMessage(String json) {
        EventEnvelope event = Json.fromJson(json, EventEnvelope.class);
        if (!EventTypes.ALLOCATION_PROPOSED.equals(event.eventType())) {
            return; // as confirmacoes dos nos tambem passam neste topico
        }
        PlanProposal proposal = Json.convert(event.payload(), PlanProposal.class);
        if (!nodeId.equals(proposal.nodeId())) {
            return; // proposta para outro no
        }
        PlanConfirmation confirmation = control.apply(proposal);
        if (confirmation != null) {
            publisher.publishConfirmation(confirmation);
        }
    }
}
