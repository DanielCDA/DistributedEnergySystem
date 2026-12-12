package com.energia.consumernode;

import com.energia.common.EventEnvelope;
import com.energia.common.EventTypes;
import com.energia.common.Json;
import com.energia.common.NodeSnapshot;
import com.energia.common.PlanConfirmation;
import com.energia.common.Topics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Publica o estado do no (telemetria), o heartbeat e as confirmacoes de planos.
 *
 * A sequence e baseada no relogio (milissegundos) e so sobe: depois de um reinicio do no
 * continua a crescer, por isso o Coordinator nunca confunde um evento novo com um atrasado.
 * Os metodos sao synchronized para que a ordem das sequences seja a ordem real de envio.
 */
@Component
public class NodePublisher {

    private static final Logger log = LoggerFactory.getLogger(NodePublisher.class);

    private final EventPublisher publisher;
    private final BalanceService balanceService;
    private final String nodeId;
    private final AtomicLong sequence = new AtomicLong();
    private volatile EventEnvelope lastTelemetry;

    public NodePublisher(EventPublisher publisher, BalanceService balanceService,
                         @Value("${energia.node-id}") String nodeId) {
        this.publisher = publisher;
        this.balanceService = balanceService;
        this.nodeId = nodeId;
    }

    private long nextSequence() {
        return sequence.updateAndGet(previous -> Math.max(previous + 1, System.currentTimeMillis()));
    }

    /** Publica a fotografia completa do estado, com o tipo de evento indicado. */
    public synchronized void publishState(String eventType) {
        NodeSnapshot snapshot = balanceService.snapshot();
        EventEnvelope event = EventEnvelope.of(eventType, nodeId, nextSequence(), Json.toMap(snapshot));
        lastTelemetry = event;
        publisher.publish(Topics.TELEMETRY, nodeId, event);
        if (!EventTypes.NODE_STATE.equals(eventType)) {
            log.info("Evento {} publicado (sequence {}, balanco {} kW)", eventType, event.sequence(), snapshot.netKw());
        }
    }

    public synchronized void publishHeartbeat() {
        EventEnvelope event = EventEnvelope.of(EventTypes.NODE_HEARTBEAT, nodeId, nextSequence(),
                Map.of("status", "UP"));
        publisher.publish(Topics.HEALTH, nodeId, event);
    }

    /** Responde a uma proposta do Coordinator (aceite ou recusada). */
    public synchronized void publishConfirmation(PlanConfirmation confirmation) {
        EventEnvelope event = EventEnvelope.of(EventTypes.ALLOCATION_CONFIRMED, nodeId, nextSequence(),
                Json.toMap(confirmation)).withCorrelationId(String.valueOf(confirmation.planVersion()));
        publisher.publish(Topics.ALLOCATION, nodeId, event);
    }

    @Scheduled(fixedRate = 5000)
    public void periodicState() {
        publishState(EventTypes.NODE_STATE);
    }

    @Scheduled(fixedRate = 2000)
    public void heartbeat() {
        publishHeartbeat();
    }

    // ---- Apoio aos testes de duplicados e atrasados ----

    /** Volta a publicar o ultimo evento de telemetria, igual (mesmo eventId). */
    public synchronized EventEnvelope resendLast() {
        EventEnvelope last = lastTelemetry;
        if (last == null) {
            return null;
        }
        publisher.publish(Topics.TELEMETRY, nodeId, last);
        log.info("Evento {} reenviado (duplicado de proposito)", last.eventId());
        return last;
    }

    /** Publica um evento novo mas com uma sequence antiga, como se tivesse chegado atrasado. */
    public synchronized EventEnvelope publishStale() {
        NodeSnapshot snapshot = balanceService.snapshot();
        long oldSequence = sequence.get() - 60_000;
        EventEnvelope event = EventEnvelope.of(EventTypes.PRODUCTION_UPDATED, nodeId, oldSequence, Json.toMap(snapshot));
        publisher.publish(Topics.TELEMETRY, nodeId, event);
        log.info("Evento atrasado publicado de proposito (sequence {})", oldSequence);
        return event;
    }
}
