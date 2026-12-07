package com.energia.consumernode;

import com.energia.common.EventEnvelope;
import com.energia.common.EventTypes;
import com.energia.common.Topics;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** Endpoint temporario do Dia 1: publica um evento de teste. */
@RestController
@RequestMapping("/api")
public class TestEventController {

    private final EventPublisher publisher;
    private final String nodeId;
    private final AtomicLong sequence = new AtomicLong();

    public TestEventController(EventPublisher publisher, @Value("${energia.node-id}") String nodeId) {
        this.publisher = publisher;
        this.nodeId = nodeId;
    }

    @PostMapping("/test-event")
    public EventEnvelope send() {
        EventEnvelope event = EventEnvelope.of(
                EventTypes.PRODUCTION_UPDATED, nodeId, sequence.incrementAndGet(),
                Map.of("mensagem", "evento de teste de " + nodeId));
        publisher.publish(Topics.TELEMETRY, nodeId, event);
        return event;
    }
}
