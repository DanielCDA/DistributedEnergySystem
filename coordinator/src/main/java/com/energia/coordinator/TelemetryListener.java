package com.energia.coordinator;

import com.energia.common.EventEnvelope;
import com.energia.common.Json;
import com.energia.common.Topics;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Dia 1: apenas le e regista os eventos de telemetria. */
@Component
public class TelemetryListener {

    private static final Logger log = LoggerFactory.getLogger(TelemetryListener.class);

    @KafkaListener(topics = Topics.TELEMETRY, groupId = "coordinator")
    public void onTelemetry(ConsumerRecord<String, String> record) {
        EventEnvelope event = Json.fromJson(record.value(), EventEnvelope.class);
        log.info("RECEBI {} de {} (sequence {}) | particao {}, offset {} | {}",
                event.eventType(), event.nodeId(), event.sequence(),
                record.partition(), record.offset(), event.payload());
    }
}
