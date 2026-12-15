package com.energia.coordinator;

import com.energia.common.EventEnvelope;
import com.energia.common.EventTypes;
import com.energia.common.Json;
import com.energia.common.NodeSnapshot;
import com.energia.common.Sim;
import com.energia.common.Topics;
import org.springframework.stereotype.Service;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Processa cada evento de telemetria:
 *  1. descarta duplicados (mesmo eventId);
 *  2. descarta atrasados e fora de ordem (sequence menor ou igual a ultima desse no);
 *  3. actualiza o estado global;
 *  4. detecta excedentes e deficits e publica os eventos correspondentes
 *     (SURPLUS_DETECTED + OFFER_CREATED, DEFICIT_DETECTED + REQUEST_CREATED).
 *
 * O eventId so e marcado como processado no fim (at-least-once: confirma-se depois de processar).
 */
@Service
public class TelemetryProcessor {

    private static final double ANNOUNCE_STEP_KW = 0.1;

    private final DeduplicationService deduplication;
    private final GlobalState state;
    private final OperationLogService operations;
    private final CoordinatorPublisher publisher;

    private final AtomicLong received = new AtomicLong();
    private final AtomicLong processed = new AtomicLong();
    private final AtomicLong duplicates = new AtomicLong();
    private final AtomicLong stale = new AtomicLong();
    private final AtomicLong removedIgnored = new AtomicLong();

    public TelemetryProcessor(DeduplicationService deduplication, GlobalState state,
                              OperationLogService operations, CoordinatorPublisher publisher) {
        this.deduplication = deduplication;
        this.state = state;
        this.operations = operations;
        this.publisher = publisher;
    }

    public void process(String json) {
        EventEnvelope event = Json.fromJson(json, EventEnvelope.class);
        received.incrementAndGet();

        if (deduplication.isProcessed(event.eventId())) {
            duplicates.incrementAndGet();
            operations.log("DUPLICATE_DISCARDED", event.nodeId(),
                    "eventId " + event.eventId() + " (" + event.eventType() + ") ja tinha sido processado");
            return;
        }

        NodeSnapshot snapshot = Json.convert(event.payload(), NodeSnapshot.class);
        GlobalState.Result result = state.apply(event.nodeId(), event.sequence(), snapshot);

        if (result == GlobalState.Result.REMOVED) {
            // No eliminado: o evento e ignorado (sem registo, para nao encher o log a cada 5 s)
            removedIgnored.incrementAndGet();
            deduplication.markProcessed(event.eventId());
            return;
        }

        if (result == GlobalState.Result.STALE) {
            stale.incrementAndGet();
            operations.log("STALE_DISCARDED", event.nodeId(),
                    event.eventType() + " com sequence " + event.sequence() + " mais antiga que a ja recebida");
            deduplication.markProcessed(event.eventId());
            return;
        }

        processed.incrementAndGet();
        if (result == GlobalState.Result.NEW_NODE) {
            operations.log("NODE_REGISTERED", event.nodeId(), "no registado na rede");
        } else if (result == GlobalState.Result.RECOVERED) {
            // O no voltou: anuncia-se de novo (limpa a ultima classificacao) e a rede e reavaliada
            state.get(event.nodeId()).setLastClassification("");
            publisher.publish(Topics.HEALTH, event.nodeId(), EventTypes.NODE_RECOVERED,
                    Map.of("nodeId", event.nodeId()), null);
            operations.log("NODE_RECOVERED", event.nodeId(), "no voltou a enviar estado; rede reavaliada com ele");
        }
        detect(state.get(event.nodeId()), snapshot);
        deduplication.markProcessed(event.eventId());
    }

    /** Classifica o no (excedente, deficit ou equilibrado) e anuncia quando muda. */
    private void detect(NodeView view, NodeSnapshot snapshot) {
        double net = snapshot.netKw();
        String classification = net > Sim.EPSILON ? "SURPLUS" : (net < -Sim.EPSILON ? "DEFICIT" : "BALANCED");
        double amount = Math.abs(net);

        boolean classChanged;
        boolean amountChanged;
        synchronized (view) {
            classChanged = !classification.equals(view.getLastClassification());
            amountChanged = Math.abs(amount - view.getLastAnnouncedKw()) >= ANNOUNCE_STEP_KW;
            if (classChanged || amountChanged) {
                view.setLastClassification(classification);
                view.setLastAnnouncedKw(amount);
            }
        }
        if (!classChanged && !amountChanged) {
            return;
        }

        String nodeId = view.getNodeId();
        double kw = Sim.round3(amount);
        double kwh = Sim.round3(amount * Sim.TICK_HOURS);

        if ("SURPLUS".equals(classification)) {
            publisher.publish(Topics.MARKET, nodeId, EventTypes.SURPLUS_DETECTED,
                    Map.of("nodeId", nodeId, "surplusKw", kw, "surplusKwh", kwh), null);
            // O excedente passa a ser uma oferta no mercado de energia
            publisher.publish(Topics.MARKET, nodeId, EventTypes.OFFER_CREATED,
                    Map.of("nodeId", nodeId, "offerKw", kw, "offerKwh", kwh), null);
            operations.log("SURPLUS_DETECTED", nodeId, "excedente de " + kw + " kW (oferta criada)");
        } else if ("DEFICIT".equals(classification)) {
            publisher.publish(Topics.MARKET, nodeId, EventTypes.DEFICIT_DETECTED,
                    Map.of("nodeId", nodeId, "deficitKw", kw, "deficitKwh", kwh), null);
            // O defice passa a ser um pedido no mercado de energia
            publisher.publish(Topics.MARKET, nodeId, EventTypes.REQUEST_CREATED,
                    Map.of("nodeId", nodeId, "requestKw", kw, "requestKwh", kwh), null);
            operations.log("DEFICIT_DETECTED", nodeId, "defice de " + kw + " kW (pedido criado)");
        } else {
            operations.log("BALANCED", nodeId, "no equilibrado");
        }
    }

    public Map<String, Long> metrics() {
        return Map.of(
                "received", received.get(),
                "processed", processed.get(),
                "duplicatesDiscarded", duplicates.get(),
                "staleDiscarded", stale.get(),
                "removedIgnored", removedIgnored.get());
    }
}
