package com.energia.coordinator;

import com.energia.common.EventTypes;
import com.energia.common.Topics;
import org.springframework.stereotype.Service;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Eliminar e readmitir nos.
 *
 * Eliminar um no e diferente de ele ficar UNAVAILABLE:
 *  - UNAVAILABLE: o no parou de dar sinais; se voltar a enviar telemetria, recupera sozinho (demo 10);
 *  - eliminado: o no sai da rede de vez. Mesmo que o contentor continue a correr, a sua telemetria
 *    e os seus heartbeats sao ignorados, e ele nao volta a aparecer, nem depois de reiniciar o Coordinator.
 * So volta com um pedido explicito de readmissao (o script novo-no faz esse pedido).
 */
@Service
public class NodeRemovalService {

    private final GlobalState state;
    private final RemovedNodeRepository repository;
    private final AllocationService allocationService;
    private final CoordinatorPublisher publisher;
    private final OperationLogService operations;

    public NodeRemovalService(GlobalState state, RemovedNodeRepository repository,
                              AllocationService allocationService, CoordinatorPublisher publisher,
                              OperationLogService operations) {
        this.state = state;
        this.repository = repository;
        this.allocationService = allocationService;
        this.publisher = publisher;
        this.operations = operations;
        // Carrega os eliminados antes de os consumidores Kafka arrancarem
        repository.findAll().forEach(node -> state.remove(node.getNodeId()));
    }

    /** @return quantas alocacoes foram canceladas */
    public int remove(String nodeId) {
        repository.save(new RemovedNode(nodeId, System.currentTimeMillis()));
        state.remove(nodeId);
        // Mesmo tratamento de uma falha: cancela as alocacoes do no e forca um plano novo sem ele
        int cancelled = allocationService.onNodeUnavailable(nodeId);
        publisher.publish(Topics.HEALTH, nodeId, EventTypes.NODE_REMOVED, Map.of("nodeId", nodeId), null);
        operations.log("NODE_REMOVED", nodeId,
                "no eliminado da rede; " + cancelled + " alocacoes canceladas; os seus eventos passam a ser ignorados");
        return cancelled;
    }

    /** O no volta a ser aceite e aparece de novo com a proxima telemetria que enviar. */
    public boolean readmit(String nodeId) {
        boolean wasRemoved = state.isRemoved(nodeId);
        repository.deleteById(nodeId);
        state.readmit(nodeId);
        if (wasRemoved) {
            operations.log("NODE_READMITTED", nodeId, "no readmitido; volta a rede com a proxima telemetria");
        }
        return wasRemoved;
    }

    public List<RemovedNode> list() {
        return repository.findAll().stream()
                .sorted(Comparator.comparing(RemovedNode::getNodeId))
                .toList();
    }
}
