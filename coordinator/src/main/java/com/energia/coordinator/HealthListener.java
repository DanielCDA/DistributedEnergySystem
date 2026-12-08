package com.energia.coordinator;

import com.energia.common.EventEnvelope;
import com.energia.common.Json;
import com.energia.common.Topics;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Le os heartbeats dos nos e regista o ultimo sinal de vida de cada um. */
@Component
public class HealthListener {

    private final GlobalState state;

    public HealthListener(GlobalState state) {
        this.state = state;
    }

    @KafkaListener(topics = Topics.HEALTH, groupId = "coordinator-health")
    public void onHealth(String json) {
        EventEnvelope event = Json.fromJson(json, EventEnvelope.class);
        state.touch(event.nodeId());
    }
}
