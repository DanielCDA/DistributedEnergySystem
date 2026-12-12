package com.energia.coordinator;

import org.springframework.stereotype.Component;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Livro de contas dos pedidos a central: por no, o ultimo pedido e quanta energia a central aceitou dar.
 *
 * O pedido e assincrono (vai e volta pelo Kafka). Ate a resposta chegar, o algoritmo precisa de
 * assumir alguma coisa:
 *  - se ja havia uma concessao para o mesmo defice, mantem-se (evita oscilar a cada tick);
 *  - se o defice e novo, assume-se que a central aceita tudo (otimista) ate a resposta dizer o contrario.
 */
@Component
public class CentralLedger {

    private static final double SAME_DEMAND_KW = 0.05;

    private record Entry(long tick, double requestedKw, double grantedKw) {
    }

    private final ConcurrentMap<String, Entry> entries = new ConcurrentHashMap<>();

    /** Falta pedir (ou voltar a pedir, num tick novo) energia a central para este no? */
    public boolean needsRequest(String nodeId, long tick, double residualKw) {
        Entry entry = entries.get(nodeId);
        return entry == null
                || entry.tick() != tick
                || Math.abs(entry.requestedKw() - residualKw) >= SAME_DEMAND_KW;
    }

    public void markRequested(String nodeId, long tick, double residualKw) {
        Entry previous = entries.get(nodeId);
        boolean sameDemand = previous != null && Math.abs(previous.requestedKw() - residualKw) < SAME_DEMAND_KW;
        double assumedGrant = sameDemand ? previous.grantedKw() : residualKw;
        entries.put(nodeId, new Entry(tick, residualKw, assumedGrant));
    }

    /** Guarda a resposta da central, se ainda for a resposta ao ultimo pedido (ignora respostas antigas). */
    public void recordGrant(String nodeId, double requestedKw, double grantedKw) {
        entries.computeIfPresent(nodeId, (id, entry) ->
                Math.abs(entry.requestedKw() - requestedKw) < SAME_DEMAND_KW
                        ? new Entry(entry.tick(), entry.requestedKw(), grantedKw)
                        : entry);
    }

    public void clear(String nodeId) {
        entries.remove(nodeId);
    }

    public List<String> nodeIds() {
        return new ArrayList<>(entries.keySet());
    }

    /** Quanta energia da central o algoritmo pode contar para cada no. */
    public Map<String, Double> grants() {
        Map<String, Double> grants = new HashMap<>();
        entries.forEach((nodeId, entry) -> grants.put(nodeId, entry.grantedKw()));
        return grants;
    }
}