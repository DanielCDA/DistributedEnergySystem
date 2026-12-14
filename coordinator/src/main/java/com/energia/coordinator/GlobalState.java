package com.energia.coordinator;

import com.energia.common.NodeSnapshot;
import org.springframework.stereotype.Component;
import java.util.Collection;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Estado global da rede, por no. Varios consumidores Kafka escrevem aqui ao mesmo tempo
 * (um por particao), por isso o mapa e concorrente e cada no tem o seu proprio bloqueio.
 */
@Component
public class GlobalState {

    /** NEW_NODE: no visto pela primeira vez. RECOVERED: no que estava UNAVAILABLE e voltou. STALE: evento atrasado. */
    public enum Result { NEW_NODE, UPDATED, RECOVERED, STALE }

    private final ConcurrentMap<String, NodeView> nodes = new ConcurrentHashMap<>();

    /** Aplica uma fotografia de um no, a menos que seja atrasada (sequence menor ou igual a ultima). */
    public Result apply(String nodeId, long sequence, NodeSnapshot snapshot) {
        boolean isNew = !nodes.containsKey(nodeId);
        NodeView view = nodes.computeIfAbsent(nodeId, NodeView::new);
        synchronized (view) {
            if (sequence <= view.getLastSequence()) {
                return Result.STALE;
            }
            boolean wasUnavailable = "UNAVAILABLE".equals(view.getStatus());
            view.setLastSequence(sequence);
            view.setSnapshot(snapshot);
            view.setLastSeenMillis(System.currentTimeMillis());
            view.setStatus("AVAILABLE");
            if (isNew) {
                return Result.NEW_NODE;
            }
            return wasUnavailable ? Result.RECOVERED : Result.UPDATED;
        }
    }

    /**
     * Regista um sinal de vida (heartbeat) de um no ja conhecido.
     * Um no UNAVAILABLE so volta a AVAILABLE quando enviar telemetria nova (o seu estado actual),
     * para a rede nunca planear com uma fotografia velha.
     */
    public void touch(String nodeId) {
        NodeView view = nodes.get(nodeId);
        if (view != null) {
            view.setLastSeenMillis(System.currentTimeMillis());
        }
    }

    public Collection<NodeView> all() {
        return nodes.values();
    }

    public NodeView get(String nodeId) {
        return nodes.get(nodeId);
    }
}
