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
        try {
            kafkaTemplate.send(topic, key, Json.toJson(event)).whenComplete((result, error) -> {
                if (error != null) {
                    log.warn("Falha ao publicar {} em {}: {}", event.eventType(), topic, error.getMessage());
                } else {
                    log.debug("Publicado {} em {} (chave {}, particao {}, offset {})",
                            event.eventType(), topic, key,
                            result.getRecordMetadata().partition(), result.getRecordMetadata().offset());
                }
            });
        } catch (Exception e) {
            // Kafka indisponivel: o no continua a funcionar e tenta de novo no proximo ciclo
            log.warn("Nao foi possivel publicar {} em {}: {}", event.eventType(), topic, e.getMessage());
        }
    }
}
