package com.energia.coordinator;

import com.energia.common.EventEnvelope;
import com.energia.common.EventTypes;
import com.energia.common.Json;
import com.energia.common.PlanConfirmation;
import com.energia.common.Topics;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Le as confirmacoes (e recusas) que os nos enviam em resposta as propostas.
 * O topico energy.allocation tambem leva as propostas do proprio Coordinator, que sao ignoradas aqui.
 */
@Component
public class AllocationConfirmationListener {

    private final AllocationService allocationService;

    public AllocationConfirmationListener(AllocationService allocationService) {
        this.allocationService = allocationService;
    }

    @KafkaListener(topics = Topics.ALLOCATION, groupId = "coordinator-allocation")
    public void onMessage(String json) {
        EventEnvelope event = Json.fromJson(json, EventEnvelope.class);
        if (!EventTypes.ALLOCATION_CONFIRMED.equals(event.eventType())) {
            return;
        }
        allocationService.onConfirmation(Json.convert(event.payload(), PlanConfirmation.class));
    }
}
