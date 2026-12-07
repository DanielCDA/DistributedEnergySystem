package com.energia.consumernode;

import com.energia.common.EventEnvelope;
import com.energia.common.Json;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/** Publica eventos no Kafka. A chave da mensagem decide a particao. */
@Component
public class EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(EventPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;

    public EventPublisher(KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void publish(String topic, String key, EventEnvelope event) {
        kafkaTemplate.send(topic, key, Json.toJson(event)).whenComplete((result, error) -> {
            if (error != null) {
                log.error("Falha ao publicar {} em {}: {}", event.eventType(), topic, error.getMessage());
            } else {
                log.info("Publicado {} em {} (chave {}, particao {}, offset {})",
                        event.eventType(), topic, key,
                        result.getRecordMetadata().partition(), result.getRecordMetadata().offset());
            }
        });
    }
}
