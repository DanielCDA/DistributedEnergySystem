package com.energia.coordinator;

import com.energia.common.AllocationItem;
import com.energia.common.EventTypes;
import com.energia.common.Json;
import com.energia.common.NodeSnapshot;
import com.energia.common.PlanConfirmation;
import com.energia.common.PlanProposal;
import com.energia.common.Sim;
import com.energia.common.SimClock;
import com.energia.common.Topics;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * O orquestrador da alocacao. Num unico sitio, e por esta ordem:
 *  1. le o estado dos nos;
 *  2. corre a regra (AllocationPolicy) e obtem um plano;
 *  3. pede energia a central se ainda faltar;
 *  4. so publica o plano se ele MUDOU (compara impressoes digitais);
 *  5. espera as confirmacoes dos nos; sem elas (recusa ou tempo esgotado), volta a tentar.
 *
 * Todos os metodos publicos sao synchronized: ha um unico decisor de cada vez.
 */
@Service
public class AllocationService {

    private static final long CONFIRMATION_TIMEOUT_MS = 6000;
    private static final long RETRY_DELAY_MS = 3000;

    private final GlobalState state;
    private final AllocationPolicy policy;
    private final CentralLedger ledger;
    private final CentralClient centralClient;
    private final CoordinatorPublisher publisher;
    private final AllocationRepository repository;
    private final OperationLogService operations;
    private final SimClock clock;

    private long planVersion = 0;
    private String currentFingerprint = "";
    private String planStatus = "NONE";
    private long planCreatedAtMillis;
    private long blockedUntilMillis;
    private Set<String> planParticipants = new HashSet<>();
    private final Set<String> planConfirmed = new HashSet<>();
    private AllocationPlan publishedPlan = new AllocationPlan(List.of(), Map.of(), Map.of());

    public AllocationService(GlobalState state, AllocationPolicy policy, CentralLedger ledger,
                             CentralClient centralClient, CoordinatorPublisher publisher,
                             AllocationRepository repository, OperationLogService operations, SimClock clock) {
        this.state = state;
        this.policy = policy;
        this.ledger = ledger;
        this.centralClient = centralClient;
        this.publisher = publisher;
        this.repository = repository;
        this.operations = operations;
        this.clock = clock;
    }

    /** Reavalia a rede de segundo a segundo. Se nada mudou, nao publica nada. */
    @Scheduled(fixedDelay = 1000)
    public synchronized void evaluate() {
        List<NodeInput> inputs = buildInputs();
        if (inputs.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();

        AllocationPlan plan = policy.plan(inputs, ledger.grants());
        requestCentral(plan, clock.tickIndex());
        plan = policy.plan(inputs, ledger.grants()); // volta a calcular, ja a contar com o que a central vai dar

        String fingerprint = fingerprint(inputs, plan);
        if (fingerprint.equals(currentFingerprint)) {
            checkConfirmationTimeout(now);
            return;
        }
        if (now < blockedUntilMillis) {
            return; // espera um pouco depois de uma recusa ou de um tempo esgotado
        }
        publishPlan(inputs, plan, fingerprint, now);
    }

    /** Resposta de um no a uma proposta. */
    public synchronized void onConfirmation(PlanConfirmation confirmation) {
        if (confirmation.planVersion() != planVersion) {
            return; // confirmacao de um plano que ja foi substituido
        }
        if (!confirmation.accepted()) {
            planStatus = "REJECTED";
            updateStatus(AllocationStatus.REJECTED);
            currentFingerprint = "";
            blockedUntilMillis = System.currentTimeMillis() + RETRY_DELAY_MS;
            operations.log("PLAN_REJECTED", confirmation.nodeId(),
                    "plano v" + planVersion + " recusado: " + confirmation.reason());
            return;
        }
        planConfirmed.add(confirmation.nodeId());
        if ("PROPOSED".equals(planStatus) && planConfirmed.containsAll(planParticipants)) {
            planStatus = "CONFIRMED";
            updateStatus(AllocationStatus.CONFIRMED);
            operations.log("PLAN_CONFIRMED", "coordinator",
                    "plano v" + planVersion + " confirmado por " + planConfirmed.size() + " nos");
        }
    }

    /**
     * Um no deixou de dar sinais: passa a UNAVAILABLE e as alocacoes em que participava sao canceladas.
     * Como o no ja nao conta para os calculos, a impressao digital muda e o proximo ciclo de avaliacao
     * (no maximo 1 s) publica um plano novo, ja sem ele. E synchronized como o resto: nao ha
     * nenhuma avaliacao a meio enquanto o estado do no muda.
     *
     * @return quantas alocacoes foram canceladas
     */
    public synchronized int onNodeUnavailable(String nodeId) {
        NodeView view = state.get(nodeId);
        if (view != null) {
            view.setStatus("UNAVAILABLE");
        }

        List<Allocation> active = repository.findByStatusIn(
                List.of(AllocationStatus.PROPOSED, AllocationStatus.CONFIRMED));
        List<Allocation> affected = new ArrayList<>();
        for (Allocation a : active) {
            if (nodeId.equals(a.getFromNodeId()) || nodeId.equals(a.getToNodeId())) {
                a.setStatus(AllocationStatus.CANCELLED);
                affected.add(a);
            }
        }
        if (!affected.isEmpty()) {
            repository.saveAll(affected);
        }

        ledger.clear(nodeId);
        planConfirmed.remove(nodeId);
        if (planParticipants.contains(nodeId)) {
            planStatus = "CANCELLED";   // o plano em vigor incluia este no
        }
        currentFingerprint = "";        // forca um plano novo no proximo ciclo
        blockedUntilMillis = 0;
        return affected.size();
    }

    public synchronized PlanView view() {
        return new PlanView(planVersion, planStatus,
                planParticipants.stream().sorted().toList(),
                planConfirmed.stream().sorted().toList(),
                publishedPlan.allocations(), publishedPlan.residualKw(), publishedPlan.unmetKw());
    }

    // ------------------------------------------------------------------ passos internos

    private List<NodeInput> buildInputs() {
        List<NodeInput> inputs = new ArrayList<>();
        for (NodeView view : state.all()) {
            NodeSnapshot s = view.getSnapshot();
            if (s == null || !"AVAILABLE".equals(view.getStatus())) {
                continue;
            }
            inputs.add(new NodeInput(view.getNodeId(), s.nodePriority(), s.netKw(),
                    s.storage().maxChargeKw(), s.storage().maxDischargeKw()));
        }
        inputs.sort(Comparator.comparing(NodeInput::nodeId));
        return inputs;
    }

    /** Pede a central o defice que sobrou, uma vez por tick e por no. */
    private void requestCentral(AllocationPlan plan, long tick) {
        for (Map.Entry<String, Double> entry : plan.residualKw().entrySet()) {
            String nodeId = entry.getKey();
            double residual = entry.getValue();
            if (ledger.needsRequest(nodeId, tick, residual)) {
                // O identificador inclui o tick e o valor: o mesmo pedido da sempre a mesma resposta
                String requestId = "central-" + nodeId + "-" + tick + "-" + Math.round(residual * 100);
                ledger.markRequested(nodeId, tick, residual);
                centralClient.request(nodeId, residual * Sim.TICK_HOURS, requestId);
            }
        }
        for (String nodeId : ledger.nodeIds()) {
            if (!plan.residualKw().containsKey(nodeId)) {
                ledger.clear(nodeId);
            }
        }
    }

    /**
     * A "impressao digital" do plano: um texto que resume os nos e as alocacoes (a 0,01 kW).
     * Dois planos com a mesma impressao digital sao o mesmo plano.
     */
    private String fingerprint(List<NodeInput> inputs, AllocationPlan plan) {
        String nodes = inputs.stream().map(NodeInput::nodeId).sorted().collect(Collectors.joining(","));
        String allocations = plan.allocations().stream()
                .map(a -> a.type() + ":" + a.fromNodeId() + ">" + a.toNodeId() + ":"
                        + String.format(Locale.ROOT, "%.2f", a.powerKw()))
                .sorted()
                .collect(Collectors.joining("|"));
        return nodes + "#" + allocations;
    }

    private void publishPlan(List<NodeInput> inputs, AllocationPlan plan, String fingerprint, long now) {
        // 1. O plano anterior deixa de valer
        List<Allocation> previous = repository.findByStatusIn(
                List.of(AllocationStatus.PROPOSED, AllocationStatus.CONFIRMED));
        previous.forEach(a -> a.setStatus(AllocationStatus.SUPERSEDED));
        repository.saveAll(previous);

        // 2. Versao nova. Baseada no relogio, para continuar a crescer depois de um reinicio
        planVersion = Math.max(planVersion + 1, now);
        currentFingerprint = fingerprint;
        planStatus = "PROPOSED";
        planCreatedAtMillis = now;
        planConfirmed.clear();
        planParticipants = inputs.stream().map(NodeInput::nodeId).collect(Collectors.toCollection(HashSet::new));
        publishedPlan = plan;

        // 3. Dar um identificador a cada alocacao, guarda-la e entrega-la aos nos envolvidos
        Map<String, List<AllocationItem>> itemsByNode = new LinkedHashMap<>();
        for (NodeInput n : inputs) {
            itemsByNode.put(n.nodeId(), new ArrayList<>());
        }
        List<Allocation> rows = new ArrayList<>();
        int counter = 0;
        for (PlannedAllocation p : plan.allocations()) {
            counter++;
            AllocationItem item = new AllocationItem("alloc-" + planVersion + "-" + counter,
                    p.type(), p.fromNodeId(), p.toNodeId(), p.powerKw());
            rows.add(toRow(item));
            if (itemsByNode.containsKey(p.fromNodeId())) {
                itemsByNode.get(p.fromNodeId()).add(item);
            }
            if (!p.toNodeId().equals(p.fromNodeId()) && itemsByNode.containsKey(p.toNodeId())) {
                itemsByNode.get(p.toNodeId()).add(item);
            }
        }
        repository.saveAll(rows);

        // 4. Uma proposta por no (mesmo vazia): a chave e o nodeId, por isso cada no ve as suas por ordem
        for (Map.Entry<String, List<AllocationItem>> entry : itemsByNode.entrySet()) {
            PlanProposal proposal = new PlanProposal(planVersion, entry.getKey(), entry.getValue());
            publisher.publish(Topics.ALLOCATION, entry.getKey(), EventTypes.ALLOCATION_PROPOSED,
                    Json.toMap(proposal), null);
        }
        operations.log("PLAN_PROPOSED", "coordinator", "plano v" + planVersion + ": " + summary(plan));
    }

    private void checkConfirmationTimeout(long now) {
        if ("PROPOSED".equals(planStatus) && now - planCreatedAtMillis > CONFIRMATION_TIMEOUT_MS) {
            Set<String> missing = new HashSet<>(planParticipants);
            missing.removeAll(planConfirmed);
            planStatus = "TIMEOUT";
            updateStatus(AllocationStatus.CANCELLED);
            currentFingerprint = "";
            blockedUntilMillis = now + RETRY_DELAY_MS;
            operations.log("PLAN_TIMEOUT", "coordinator",
                    "plano v" + planVersion + " sem confirmacao de " + missing + "; vai ser proposto de novo");
        }
    }

    /** Muda o estado das alocacoes do plano actual que ainda estao PROPOSED. */
    private void updateStatus(AllocationStatus status) {
        List<Allocation> rows = repository.findByPlanVersion(planVersion);
        for (Allocation row : rows) {
            if (row.getStatus() == AllocationStatus.PROPOSED) {
                row.setStatus(status);
            }
        }
        repository.saveAll(rows);
    }

    private Allocation toRow(AllocationItem item) {
        Allocation row = new Allocation();
        row.setAllocationId(item.allocationId());
        row.setPlanVersion(planVersion);
        row.setType(item.type());
        row.setFromNodeId(item.fromNodeId());
        row.setToNodeId(item.toNodeId());
        row.setPowerKw(item.powerKw());
        row.setStatus(AllocationStatus.PROPOSED);
        row.setCreatedAt(Instant.now().toString());
        return row;
    }

    private String summary(AllocationPlan plan) {
        if (plan.allocations().isEmpty()) {
            return "sem alocacoes (rede equilibrada)";
        }
        String text = plan.allocations().stream()
                .map(a -> a.type() + " " + a.fromNodeId() + ">" + a.toNodeId() + " " + a.powerKw() + "kW")
                .collect(Collectors.joining("; "));
        if (!plan.unmetKw().isEmpty()) {
            text += " | NAO SATISFEITO: " + plan.unmetKw();
        }
        return text;
    }
}
