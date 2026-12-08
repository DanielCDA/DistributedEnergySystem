package com.energia.coordinator;

import com.energia.common.Topics;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Le a telemetria dos nos. concurrency = 3: um consumidor por particao, a processar em paralelo.
 * Como a chave e o nodeId, os eventos de cada no chegam sempre pela mesma ordem ao mesmo consumidor.
 */
@Component
public class TelemetryListener {

    private final TelemetryProcessor processor;

    public TelemetryListener(TelemetryProcessor processor) {
        this.processor = processor;
    }

    @KafkaListener(topics = Topics.TELEMETRY, groupId = "coordinator", concurrency = "3")
    public void onTelemetry(String json) {
        processor.process(json);
    }
}
