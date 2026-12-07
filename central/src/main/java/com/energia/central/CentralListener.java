package com.energia.central;

import com.energia.common.EventEnvelope;
import com.energia.common.Json;
import com.energia.common.Topics;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Dia 1: apenas le e regista os pedidos dirigidos a central. */
@Component
public class CentralListener {

    private static final Logger log = LoggerFactory.getLogger(CentralListener.class);

    @KafkaListener(topics = Topics.CENTRAL, groupId = "central")
    public void onMessage(ConsumerRecord<String, String> record) {
        EventEnvelope event = Json.fromJson(record.value(), EventEnvelope.class);
        log.info("CENTRAL recebeu {} de {} | particao {}, offset {}",
                event.eventType(), event.nodeId(), record.partition(), record.offset());
    }
}
