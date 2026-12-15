package com.energia.coordinator;

import com.energia.common.AllocationType;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Concorrencia e carga. Sem Kafka: usa o mesmo codigo que o Coordinator executa em cada consumidor,
 * chamado por muitas threads ao mesmo tempo.
 */
class ConcurrencyAndLoadTest {

    @Test
    void vinteNosAEmitirEmParaleloNaoPerdemEventos() throws Exception {
        ProcessorFixture f = new ProcessorFixture();
        int nodes = 20;
        int events = 300;
        ExecutorService pool = Executors.newFixedThreadPool(nodes);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Object>> futures = new ArrayList<>();

        for (int n = 0; n < nodes; n++) {
            String nodeId = String.format("node-%02d", n);
            Callable<Object> task = () -> {
                start.await();
                for (long seq = 1; seq <= events; seq++) {
                    f.processor.process(SampleData.telemetry(nodeId, seq, SampleData.snapshot(nodeId, 3, seq, 1)));
                }
                return null;
            };
            futures.add(pool.submit(task));
        }
        start.countDown();
        for (Future<Object> future : futures) {
            future.get(60, TimeUnit.SECONDS); // propaga qualquer excepcao de uma thread
        }
        pool.shutdown();

        assertEquals((long) nodes * events, f.processor.metrics().get("processed"));
        assertEquals(0L, f.processor.metrics().get("staleDiscarded"));
        assertEquals(nodes, f.state.all().size());
        for (NodeView view : f.state.all()) {
            assertEquals(events, view.getLastSequence());
            assertEquals((double) events, view.getSnapshot().productionKw(), 0.001);
        }
    }

    @Test
    void eventosDoMesmoNoForaDeOrdemEmVariasThreadsTerminamNoMaisRecente() throws Exception {
        // Mais dificil do que na realidade: no Kafka os eventos de um no estao na mesma particao,
        // por isso chegam em ordem a um unico consumidor. Aqui chegam baralhados, de 8 threads.
        ProcessorFixture f = new ProcessorFixture();
        int total = 1000;
        List<Long> sequences = new ArrayList<>();
        for (long s = 1; s <= total; s++) {
            sequences.add(s);
        }
        Collections.shuffle(sequences, new Random(1));

        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Object>> futures = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            List<Long> chunk = new ArrayList<>();
            for (int i = t; i < total; i += threads) {
                chunk.add(sequences.get(i));
            }
            futures.add(pool.submit((Callable<Object>) () -> {
                start.await();
                for (long seq : chunk) {
                    f.processor.process(SampleData.telemetry("node-a", seq, SampleData.snapshot("node-a", 3, seq, 0)));
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<Object> future : futures) {
            future.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        long processed = f.processor.metrics().get("processed");
        long stale = f.processor.metrics().get("staleDiscarded");
        assertEquals(total, processed + stale);                          // nenhum evento se perdeu
        assertEquals(total, f.state.get("node-a").getLastSequence());    // ficou a sequence mais alta
        assertEquals((double) total, f.state.get("node-a").getSnapshot().productionKw(), 0.001); // e o seu estado
    }

    @Test
    void reenviosEmParaleloDoMesmoEventoSaoContadosComoDuplicados() throws Exception {
        ProcessorFixture f = new ProcessorFixture();
        List<String> jsons = new ArrayList<>();
        for (int n = 0; n < 50; n++) {
            jsons.add(SampleData.telemetry("node-" + n, 1, SampleData.snapshot("node-" + n, 3, 5, 1)));
        }
        // cada evento e processado uma vez e reenviado 3 vezes (de forma sequencial por evento)
        ExecutorService pool = Executors.newFixedThreadPool(10);
        List<Future<Object>> futures = new ArrayList<>();
        for (String json : jsons) {
            futures.add(pool.submit((Callable<Object>) () -> {
                for (int i = 0; i < 4; i++) {
                    f.processor.process(json);
                }
                return null;
            }));
        }
        for (Future<Object> future : futures) {
            future.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(50L, f.processor.metrics().get("processed"));
        assertEquals(150L, f.processor.metrics().get("duplicatesDiscarded"));
    }

    // ------------------------------------------------------------------ carga: o algoritmo com muitos nos

    private static List<NodeInput> randomNodes(int count, long seed) {
        Random random = new Random(seed);
        List<NodeInput> nodes = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double net = Math.round((random.nextDouble() * 12 - 6) * 100) / 100.0; // -6 a +6 kW
            nodes.add(new NodeInput(String.format("node-%03d", i), 1 + random.nextInt(5), net,
                    Math.round(random.nextDouble() * 200) / 100.0,
                    Math.round(random.nextDouble() * 200) / 100.0));
        }
        return nodes;
    }

    private static void assertPlanIsConsistent(List<NodeInput> nodes, Map<String, Double> central, AllocationPlan plan) {
        Map<String, Double> given = new HashMap<>();
        Map<String, Double> received = new HashMap<>();
        double pooled = 0;
        double handedOut = 0;
        for (PlannedAllocation a : plan.allocations()) {
            if (a.type() == AllocationType.SURPLUS_TO_COORDINATOR) {
                given.merge(a.fromNodeId(), a.powerKw(), Double::sum);
                pooled += a.powerKw();
            }
            if (a.type() == AllocationType.COORDINATOR_SUPPLY || a.type() == AllocationType.BATTERY_CHARGE) {
                handedOut += a.powerKw();
            }
            if (a.type() != AllocationType.BATTERY_CHARGE) {
                received.merge(a.toNodeId(), a.powerKw(), Double::sum);
            }
        }
        // O Coordinator nunca entrega mais do que recebeu dos nos
        assertTrue(handedOut <= pooled + 0.01, "o Coordinator entregou mais do que recebeu");
        for (NodeInput n : nodes) {
            if (n.netKw() > 0.001) {
                // Dois nos nunca usam o mesmo excedente: ninguem cede mais do que tem
                assertTrue(given.getOrDefault(n.nodeId(), 0.0) <= n.netKw() + 0.01,
                        n.nodeId() + " cedeu mais do que o excedente");
            } else if (n.netKw() < -0.001) {
                // Cada defice fica coberto (transferencias + bateria + central + corte): nem a mais nem a menos
                assertEquals(-n.netKw(), received.getOrDefault(n.nodeId(), 0.0), 0.05,
                        n.nodeId() + ": defice nao fechado");
                assertTrue(plan.allocations().stream()
                        .filter(a -> a.type() == AllocationType.BATTERY_DISCHARGE && a.toNodeId().equals(n.nodeId()))
                        .mapToDouble(PlannedAllocation::powerKw).sum() <= n.maxDischargeKw() + 0.01);
            }
            assertTrue(plan.allocations().stream()
                    .filter(a -> a.type() == AllocationType.BATTERY_CHARGE && a.toNodeId().equals(n.nodeId()))
                    .mapToDouble(PlannedAllocation::powerKw).sum() <= n.maxChargeKw() + 0.01);
        }
    }

    @Test
    void algoritmoComVinteNosEConsistenteERapido() {
        DefaultAllocationPolicy policy = new DefaultAllocationPolicy();
        List<NodeInput> nodes = randomNodes(20, 42);
        Map<String, Double> central = new HashMap<>();
        nodes.forEach(n -> central.put(n.nodeId(), 1.0));

        long begin = System.nanoTime();
        AllocationPlan plan = policy.plan(nodes, central);
        long millis = (System.nanoTime() - begin) / 1_000_000;

        assertPlanIsConsistent(nodes, central, plan);
        assertTrue(millis < 500, "20 nos demoraram " + millis + " ms");
    }

    @Test
    void algoritmoEscalaParaDuzentosNos() {
        DefaultAllocationPolicy policy = new DefaultAllocationPolicy();
        for (long seed = 1; seed <= 20; seed++) {
            List<NodeInput> nodes = randomNodes(200, seed);
            AllocationPlan plan = policy.plan(nodes, Map.of());
            assertPlanIsConsistent(nodes, Map.of(), plan);
        }
    }
}
