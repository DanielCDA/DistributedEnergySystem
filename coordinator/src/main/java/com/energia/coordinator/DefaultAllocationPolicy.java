package com.energia.coordinator;

import com.energia.common.AllocationType;
import com.energia.common.Sim;
import org.springframework.stereotype.Component;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Regra por omissao. Toda a energia partilhada passa pelo Coordinator:
 *   1. cada no com excedente entrega-o ao Coordinator (SURPLUS_TO_COORDINATOR): forma-se a reserva do Coordinator;
 *   2. o Coordinator decide quem recebe: os nos com defice, por ordem de prioridade do no (COORDINATOR_SUPPLY);
 *   3. o que faltar sai da bateria do proprio no (acima da reserva minima, dentro do limite de descarga);
 *   4. depois da energia que a central aceitou fornecer (CENTRAL_SUPPLY);
 *   5. o que ainda faltar e energia nao satisfeita (o no corta consumo de menor prioridade).
 * O que sobrar na reserva do Coordinator carrega baterias (BATTERY_CHARGE), por prioridade do no.
 * O que ainda sobrar depois disso fica sem destino (nao ha onde a guardar).
 *
 * E uma funcao pura: so usa os argumentos, nao le nem escreve nada. Por isso e facil de testar.
 */
@Component
public class DefaultAllocationPolicy implements AllocationPolicy {

    private static final double MIN_KW = 0.001;

    /** Identificador do Coordinator como origem ou destino de uma alocacao. */
    public static final String COORDINATOR = "coordinator";

    @Override
    public AllocationPlan plan(List<NodeInput> nodes, Map<String, Double> centralGrantKw) {
        List<PlannedAllocation> allocations = new ArrayList<>();
        Map<String, Double> residual = new LinkedHashMap<>();
        Map<String, Double> unmet = new LinkedHashMap<>();

        // 1. Quem tem excedente e quem tem defice
        Map<String, Double> surplusLeft = new LinkedHashMap<>();
        Map<String, Double> deficitLeft = new LinkedHashMap<>();
        for (NodeInput n : nodes) {
            if (n.netKw() > MIN_KW) {
                surplusLeft.put(n.nodeId(), n.netKw());
            } else if (n.netKw() < -MIN_KW) {
                deficitLeft.put(n.nodeId(), -n.netKw());
            }
        }

        // 2. Ordem dos nos com defice: prioridade do no (maior primeiro), depois maior defice, depois id.
        List<NodeInput> receivers = nodes.stream()
                .filter(n -> deficitLeft.containsKey(n.nodeId()))
                .sorted((a, b) -> {
                    int byPriority = Integer.compare(b.priority(), a.priority());
                    if (byPriority != 0) {
                        return byPriority;
                    }
                    int byDeficit = Double.compare(deficitLeft.get(b.nodeId()), deficitLeft.get(a.nodeId()));
                    if (byDeficit != 0) {
                        return byDeficit;
                    }
                    return a.nodeId().compareTo(b.nodeId());
                })
                .toList();

        // 3. Cada no com excedente entrega-o ao Coordinator: e a reserva que o Coordinator vai distribuir
        double pool = 0;
        for (NodeInput n : nodes) {
            double surplus = surplusLeft.getOrDefault(n.nodeId(), 0.0);
            if (surplus >= MIN_KW) {
                allocations.add(new PlannedAllocation(AllocationType.SURPLUS_TO_COORDINATOR,
                        n.nodeId(), COORDINATOR, Sim.round3(surplus)));
                pool += surplus;
            }
        }

        // 3b. O Coordinator decide quem recebe: nos com defice, por ordem de prioridade
        for (NodeInput receiver : receivers) {
            double need = deficitLeft.get(receiver.nodeId());
            double kw = Math.min(need, pool);
            if (kw < MIN_KW) {
                continue;
            }
            allocations.add(new PlannedAllocation(AllocationType.COORDINATOR_SUPPLY,
                    COORDINATOR, receiver.nodeId(), Sim.round3(kw)));
            deficitLeft.put(receiver.nodeId(), need - kw);
            pool -= kw;
        }

        // 4. Bateria do proprio no
        for (NodeInput n : receivers) {
            double need = deficitLeft.get(n.nodeId());
            double kw = Math.min(need, n.maxDischargeKw());
            if (kw >= MIN_KW) {
                allocations.add(new PlannedAllocation(AllocationType.BATTERY_DISCHARGE,
                        n.nodeId(), n.nodeId(), Sim.round3(kw)));
                deficitLeft.put(n.nodeId(), need - kw);
            }
        }

        // 5. O que falta antes de pedir a central
        for (NodeInput n : receivers) {
            double left = deficitLeft.get(n.nodeId());
            if (left >= MIN_KW) {
                residual.put(n.nodeId(), Sim.round3(left));
            }
        }

        // 6. Central
        for (NodeInput n : receivers) {
            double need = deficitLeft.get(n.nodeId());
            double kw = Math.min(need, centralGrantKw.getOrDefault(n.nodeId(), 0.0));
            if (kw >= MIN_KW) {
                allocations.add(new PlannedAllocation(AllocationType.CENTRAL_SUPPLY,
                        "central", n.nodeId(), Sim.round3(kw)));
                deficitLeft.put(n.nodeId(), need - kw);
            }
        }

        // 7. Energia nao satisfeita: o no tem de cortar consumo de menor prioridade
        for (NodeInput n : receivers) {
            double left = deficitLeft.get(n.nodeId());
            if (left >= MIN_KW) {
                unmet.put(n.nodeId(), Sim.round3(left));
                allocations.add(new PlannedAllocation(AllocationType.LOAD_SHEDDING,
                        n.nodeId(), n.nodeId(), Sim.round3(left)));
            }
        }

        // 8. O que sobrou na reserva do Coordinator carrega baterias, por prioridade do no.
        //    So sobra energia se todos os defices ficaram cobertos, por isso nenhum no esta a descarregar.
        List<NodeInput> chargers = nodes.stream()
                .filter(n -> n.maxChargeKw() >= MIN_KW)
                .sorted((a, b) -> {
                    int byPriority = Integer.compare(b.priority(), a.priority());
                    return byPriority != 0 ? byPriority : a.nodeId().compareTo(b.nodeId());
                })
                .toList();
        for (NodeInput n : chargers) {
            double kw = Math.min(pool, n.maxChargeKw());
            if (kw < MIN_KW) {
                break;
            }
            allocations.add(new PlannedAllocation(AllocationType.BATTERY_CHARGE,
                    COORDINATOR, n.nodeId(), Sim.round3(kw)));
            pool -= kw;
        }

        return new AllocationPlan(allocations, residual, unmet);
    }
}