package com.energia.coordinator;

import com.energia.common.EventEnvelope;
import com.energia.common.EventTypes;
import com.energia.common.Json;
import com.energia.common.NodeSnapshot;
import com.energia.common.PlanConfirmation;
import com.energia.common.PlanProposal;
import com.energia.common.Topics;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Teste de carga contra o Kafka REAL: simula N nos (por omissao 20) sem arrancar N processos.
 * Cada no simulado envia um heartbeat de 2 em 2 s e a telemetria de 5 em 5 s, e confirma os
 * planos que o Coordinator lhe propoe, como um no verdadeiro.
 *
 * Como usar (no IntelliJ, com o Kafka e o Coordinator ja a correr):
 *   executar LoadGenerator.main com argumentos opcionais: [numeroDeNos] [segundos] [bootstrap]
 *   ex.: 20 60 localhost:9092
 * Em http://localhost:8200 aparecem node-sim-00 ... node-sim-19. Quando o gerador termina, deixam de
 * dar sinais e, passados 6 s, o Coordinator declara-os todos indisponiveis (teste de falhas em massa).
 * Os nos simulados tem nomes proprios e nao interferem com os nos reais.
 */
public class LoadGenerator {

    public static void main(String[] args) throws Exception {
        int nodes = args.length > 0 ? Integer.parseInt(args[0]) : 20;
        int seconds = args.length > 1 ? Integer.parseInt(args[1]) : 60;
        String bootstrap = args.length > 2 ? args[2] : "localhost:9092";

        Properties p = new Properties();
        p.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap);
        p.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        p.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        p.put(ProducerConfig.ACKS_CONFIG, "all");
        p.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, "true");
        KafkaProducer<String, String> producer = new KafkaProducer<>(p);

        Map<String, Long> sequences = new ConcurrentHashMap<>();
        for (int i = 0; i < nodes; i++) {
            sequences.put(nodeId(i), 0L);
        }
        AtomicBoolean running = new AtomicBoolean(true);

        // Confirma as propostas que o Coordinator faz aos nos simulados
        Thread confirmer = new Thread(() -> confirmProposals(bootstrap, producer, sequences, running), "confirmer");
        confirmer.setDaemon(true);
        confirmer.start();

        Random random = new Random(7);
        long end = System.currentTimeMillis() + seconds * 1000L;
        long tick = 0;
        long events = 0;
        System.out.printf("A simular %d nos durante %d s contra %s%n", nodes, seconds, bootstrap);
        while (System.currentTimeMillis() < end) {
            for (int i = 0; i < nodes; i++) {
                String id = nodeId(i);
                send(producer, Topics.HEALTH, id, EventTypes.NODE_HEARTBEAT, sequences, Map.of("status", "UP"));
                events++;
                if (tick % 5 == 0) { // de 5 em 5 s
                    double production = Math.round(random.nextDouble() * 10 * 100) / 100.0;
                    double consumption = Math.round(random.nextDouble() * 10 * 100) / 100.0;
                    NodeSnapshot snapshot = new NodeSnapshot(id, 1 + (i % 5), 12.0, production, consumption, 0.0,
                            production - consumption, new NodeSnapshot.StorageInfo(0, 0, 0, 0, 0), List.of());
                    send(producer, Topics.TELEMETRY, id, EventTypes.NODE_STATE, sequences, Json.toMap(snapshot));
                    events++;
                }
            }
            tick += 2;
            Thread.sleep(2000);
        }
        running.set(false);
        producer.flush();
        producer.close();
        System.out.printf("Terminado: %d eventos enviados. Os nos simulados vao ser declarados indisponiveis em ~6 s.%n", events);
    }

    private static String nodeId(int i) {
        return String.format("node-sim-%02d", i);
    }

    private static void send(KafkaProducer<String, String> producer, String topic, String nodeId, String type,
                             Map<String, Long> sequences, Map<String, Object> payload) {
        long seq = sequences.merge(nodeId, 1L, (previous, one) -> Math.max(previous + 1, System.currentTimeMillis()));
        EventEnvelope event = EventEnvelope.of(type, nodeId, seq, payload);
        producer.send(new ProducerRecord<>(topic, nodeId, Json.toJson(event)));
    }

    private static void confirmProposals(String bootstrap, KafkaProducer<String, String> producer,
                                         Map<String, Long> sequences, AtomicBoolean running) {
        Properties c = new Properties();
        c.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap);
        c.put(ConsumerConfig.GROUP_ID_CONFIG, "load-generator-" + UUID.randomUUID());
        c.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "latest");
        c.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        c.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(c)) {
            consumer.subscribe(List.of(Topics.ALLOCATION));
            while (running.get()) {
                for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(500))) {
                    EventEnvelope event = Json.fromJson(record.value(), EventEnvelope.class);
                    if (!EventTypes.ALLOCATION_PROPOSED.equals(event.eventType())) {
                        continue;
                    }
                    PlanProposal proposal = Json.convert(event.payload(), PlanProposal.class);
                    if (sequences.containsKey(proposal.nodeId())) {
                        PlanConfirmation confirmation = new PlanConfirmation(proposal.planVersion(), proposal.nodeId(), true, "");
                        send(producer, Topics.ALLOCATION, proposal.nodeId(), EventTypes.ALLOCATION_CONFIRMED,
                                sequences, Json.toMap(confirmation));
                    }
                }
            }
        }
    }
}
