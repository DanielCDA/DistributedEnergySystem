package com.energia.coordinator;

import com.energia.common.EventTypes;
import com.energia.common.Topics;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.util.Map;

/**
 * Detector de falhas por heartbeat.
 *
 * Cada no envia um heartbeat de 2 em 2 segundos. Se passarem mais de 6 segundos (3 heartbeats
 * seguidos) sem qualquer sinal, o no e declarado indisponivel: o Coordinator publica
 * NODE_UNAVAILABLE, cancela as alocacoes em que o no participava e reavalia a rede sem ele.
 * A verificacao corre de segundo a segundo, por isso a deteccao acontece entre 6 e 7 segundos
 * depois do ultimo sinal.
 *
 * Porque 6 s: um heartbeat perdido ou atrasado (rede, pausa do garbage collector) nao deve
 * derrubar o no; tres seguidos ja e muito improvavel de ser acaso. Mais tempo tornaria a rede
 * lenta a reagir. E um compromisso entre falsos positivos e tempo de reaccao.
 *
 * O regresso e detectado em GlobalState.apply: quando um no UNAVAILABLE volta a enviar telemetria
 * passa a AVAILABLE (Result.RECOVERED) e o plano seguinte ja o inclui.
 */
@Component
public class FailureDetector {

    public static final long TIMEOUT_MILLIS = 6000;

    private final GlobalState state;
    private final AllocationService allocationService;
    private final CoordinatorPublisher publisher;
    private final OperationLogService operations;

    public FailureDetector(GlobalState state, AllocationService allocationService,
                           CoordinatorPublisher publisher, OperationLogService operations) {
        this.state = state;
        this.allocationService = allocationService;
        this.publisher = publisher;
        this.operations = operations;
    }

    @Scheduled(fixedDelay = 1000)
    public void scheduledCheck() {
        check(System.currentTimeMillis());
    }

    /** Separado do agendamento para os testes poderem escolher a hora. */
    public void check(long nowMillis) {
        for (NodeView view : state.all()) {
            long silentMillis = nowMillis - view.getLastSeenMillis();
            if ("AVAILABLE".equals(view.getStatus()) && silentMillis > TIMEOUT_MILLIS) {
                declareUnavailable(view.getNodeId(), silentMillis);
            }
        }
    }

    private void declareUnavailable(String nodeId, long silentMillis) {
        int cancelled = allocationService.onNodeUnavailable(nodeId);
        publisher.publish(Topics.HEALTH, nodeId, EventTypes.NODE_UNAVAILABLE,
                Map.of("nodeId", nodeId, "silentMs", silentMillis, "timeoutMs", TIMEOUT_MILLIS), null);
        operations.log("NODE_UNAVAILABLE", nodeId,
                "sem sinais ha " + (silentMillis / 1000) + " s (limite " + (TIMEOUT_MILLIS / 1000) + " s); "
                        + cancelled + " alocacoes canceladas; rede reavaliada sem este no");
    }
}
