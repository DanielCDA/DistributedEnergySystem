package com.energia.coordinator;

import com.energia.common.EventEnvelope;
import com.energia.common.Json;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** Publica os eventos do proprio Coordinator. */
@Component
public class CoordinatorPublisher {

    private static final Logger log = LoggerFactory.getLogger(CoordinatorPublisher.class);
    private static final String ID = "coordinator";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final AtomicLong sequence = new AtomicLong();

    public CoordinatorPublisher(KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public synchronized void publish(String topic, String key, String eventType,
                                     Map<String, Object> payload, String correlationId) {
        long seq = sequence.updateAndGet(previous -> Math.max(previous + 1, System.currentTimeMillis()));
        EventEnvelope event = EventEnvelope.of(eventType, ID, seq, payload).withCorrelationId(correlationId);
        try {
            kafkaTemplate.send(topic, key, Json.toJson(event));
        } catch (Exception e) {
            log.warn("Nao foi possivel publicar {} em {}: {}", eventType, topic, e.getMessage());
        }
    }
}
