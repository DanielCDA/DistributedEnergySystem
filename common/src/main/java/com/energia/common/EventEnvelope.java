package com.energia.common;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Envelope comum a todos os eventos.
 *
 * eventId       identificador unico (detectar duplicados)
 * eventType     tipo do evento, por exemplo ENERGY_PRODUCTION_UPDATED
 * nodeId        quem emitiu
 * sequence      numero que so sobe, por emissor (detectar atrasados e fora de ordem)
 * occurredAt    momento em que ocorreu
 * correlationId liga um pedido a sua resposta
 * payload       dados do evento
 */
public record EventEnvelope(
        String eventId,
        String eventType,
        String nodeId,
        long sequence,
        String occurredAt,
        String correlationId,
        Map<String, Object> payload) {

    public static EventEnvelope of(String eventType, String nodeId, long sequence, Map<String, Object> payload) {
        return new EventEnvelope(UUID.randomUUID().toString(), eventType, nodeId, sequence,
                Instant.now().toString(), null, payload);
    }

    public EventEnvelope withCorrelationId(String correlationId) {
        return new EventEnvelope(eventId, eventType, nodeId, sequence, occurredAt, correlationId, payload);
    }
}
