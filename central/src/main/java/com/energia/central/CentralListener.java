package com.energia.central;

import com.energia.common.CentralGrant;
import com.energia.common.CentralRequest;
import com.energia.common.EventEnvelope;
import com.energia.common.EventTypes;
import com.energia.common.Json;
import com.energia.common.Topics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

/** Le os pedidos dirigidos a central e responde no mesmo topico, com o mesmo requestId como correlacao. */
@Component
public class CentralListener {

    private static final Logger log = LoggerFactory.getLogger(CentralListener.class);

    /** Pedidos mais antigos que isto sao backlog do Kafka: o Coordinator ja fez outros mais recentes. */
    private static final Duration MAX_REQUEST_AGE = Duration.ofSeconds(15);

    private final CentralState state;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final AtomicLong sequence = new AtomicLong();

    public CentralListener(CentralState state, KafkaTemplate<String, String> kafkaTemplate) {
        this.state = state;
        this.kafkaTemplate = kafkaTemplate;
    }

    @KafkaListener(topics = Topics.CENTRAL, groupId = "central")
    public void onMessage(String json) {
        EventEnvelope event = Json.fromJson(json, EventEnvelope.class);
        if (!EventTypes.CENTRAL_REQUEST.equals(event.eventType())) {
            return; // as respostas da propria central tambem passam neste topico
        }
        if (isTooOld(event)) {
            log.info("CENTRAL: pedido {} ignorado (antigo, de {})", event.correlationId(), event.occurredAt());
            return; // senao o arranque da central gastaria o limite do tick com pedidos ja obsoletos
        }

        CentralRequest request = Json.convert(event.payload(), CentralRequest.class);
        CentralGrant grant = state.supply(request.requestId(), request.nodeId(), request.requestedKwh());

        long seq = sequence.updateAndGet(previous -> Math.max(previous + 1, System.currentTimeMillis()));
        EventEnvelope response = EventEnvelope.of(EventTypes.CENTRAL_RESPONSE, "central", seq, Json.toMap(grant))
                .withCorrelationId(request.requestId());
        kafkaTemplate.send(Topics.CENTRAL, request.requestId(), Json.toJson(response));

        log.info("CENTRAL: pedido {} de {} ({} kWh) -> concedidos {} kWh (producao {}, reserva {}), nao satisfeitos {} kWh",
                request.requestId(), request.nodeId(), grant.requestedKwh(), grant.grantedKwh(),
                grant.fromProductionKwh(), grant.fromStorageKwh(), grant.unmetKwh());
    }

    private boolean isTooOld(EventEnvelope event) {
        try {
            return Instant.parse(event.occurredAt()).isBefore(Instant.now().minus(MAX_REQUEST_AGE));
        } catch (Exception e) {
            return false; // sem data valida, trata o pedido normalmente
        }
    }
}
