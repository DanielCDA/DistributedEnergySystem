package com.energia.coordinator;

import com.energia.common.NodeSnapshot;
import com.energia.common.Sim;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** API de monitorizacao do Coordinator. */
@RestController
@RequestMapping("/api")
public class StateController {

    private final GlobalState state;
    private final TelemetryProcessor processor;
    private final OperationLogRepository operationRepository;
    private final CentralClient centralClient;
    private final AllocationService allocationService;
    private final AllocationRepository allocationRepository;

    public StateController(GlobalState state, TelemetryProcessor processor,
                           OperationLogRepository operationRepository, CentralClient centralClient,
                           AllocationService allocationService, AllocationRepository allocationRepository) {
        this.state = state;
        this.processor = processor;
        this.operationRepository = operationRepository;
        this.centralClient = centralClient;
        this.allocationService = allocationService;
        this.allocationRepository = allocationRepository;
    }

    @GetMapping("/state")
    public NetworkState state() {
        List<NetworkState.NodeState> nodes = new ArrayList<>();
        double totalSurplus = 0;
        double totalDeficit = 0;
        int available = 0;
        long now = System.currentTimeMillis();

        for (NodeView view : state.all()) {
            NodeSnapshot s = view.getSnapshot();
            if (s == null) {
                continue;
            }
            double net = s.netKw();
            String classification = net > Sim.EPSILON ? "SURPLUS" : (net < -Sim.EPSILON ? "DEFICIT" : "BALANCED");
            double surplus = net > Sim.EPSILON ? net : 0;
            double deficit = net < -Sim.EPSILON ? -net : 0;
            boolean isAvailable = "AVAILABLE".equals(view.getStatus());
            if (isAvailable) {
                available++;
                totalSurplus += surplus;
                totalDeficit += deficit;
            }
            nodes.add(new NetworkState.NodeState(view.getNodeId(), view.getStatus(), s.nodePriority(),
                    s.productionKw(), s.consumptionKw(), s.netKw(), classification,
                    Sim.round3(surplus), Sim.round3(deficit),
                    s.storage().storedKwh(), s.storage().capacityKwh(),
                    now - view.getLastSeenMillis(), s.devices().size()));
        }
        nodes.sort(Comparator.comparing(NetworkState.NodeState::nodeId));

        return new NetworkState(Sim.round3(totalSurplus), Sim.round3(totalDeficit),
                Sim.round3(totalSurplus - totalDeficit), available, nodes, processor.metrics());
    }

    @GetMapping("/operations")
    public List<OperationLog> operations(@RequestParam(defaultValue = "30") int limit) {
        int size = Math.min(Math.max(limit, 1), 200);
        return operationRepository.findAll(PageRequest.of(0, size, Sort.by(Sort.Direction.DESC, "id"))).getContent();
    }

    /** O plano de alocacao em vigor: estado, confirmacoes, alocacoes e energia nao satisfeita. */
    @GetMapping("/plan")
    public PlanView plan() {
        return allocationService.view();
    }

    /** Historico das alocacoes guardadas (PROPOSED, CONFIRMED, CANCELLED, SUPERSEDED...). */
    @GetMapping("/allocations")
    public List<Allocation> allocations(@RequestParam(defaultValue = "30") int limit) {
        int size = Math.min(Math.max(limit, 1), 200);
        return allocationRepository.findAll(PageRequest.of(0, size, Sort.by(Sort.Direction.DESC, "createdAt")))
                .getContent();
    }

    /** Apoio aos testes: pede energia a central como se fosse o Coordinator a faze-lo. */
    @PostMapping("/debug/central-request")
    public Map<String, Object> centralRequest(@RequestParam String nodeId, @RequestParam double kwh) {
        String requestId = centralClient.request(nodeId, kwh);
        return Map.of("requestId", requestId, "nodeId", nodeId, "requestedKwh", kwh);
    }
}
