package com.energia.coordinator;

import com.energia.common.AllocationType;
import com.energia.common.Sim;
import org.springframework.stereotype.Component;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Regra por omissao. Para cada no com defice, por ordem de prioridade do no:
 *   1. excedentes de outros nos;
 *   2. bateria do proprio no (acima da reserva minima, dentro do limite de descarga);
 *   3. energia que a central aceitou fornecer;
 *   4. o que ainda faltar e energia nao satisfeita (o no corta consumo de menor prioridade).
 * Com o excedente que sobrar, os nos carregam as suas baterias.
 *
 * E uma funcao pura: so usa os argumentos, nao le nem escreve nada. Por isso e facil de testar.
 */
@Component
public class DefaultAllocationPolicy implements AllocationPolicy {

    private static final double MIN_KW = 0.001;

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

        // 2. Ordens: deficits por prioridade do no (maior primeiro), depois maior defice, depois id.
        //    Doadores: maior excedente primeiro, depois id.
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

        List<NodeInput> donors = nodes.stream()
                .filter(n -> surplusLeft.containsKey(n.nodeId()))
                .sorted((a, b) -> {
                    int bySurplus = Double.compare(surplusLeft.get(b.nodeId()), surplusLeft.get(a.nodeId()));
                    if (bySurplus != 0) {
                        return bySurplus;
                    }
                    return a.nodeId().compareTo(b.nodeId());
                })
                .toList();

        // 3. Transferencias entre nos
        for (NodeInput receiver : receivers) {
            for (NodeInput donor : donors) {
                double need = deficitLeft.get(receiver.nodeId());
                double available = surplusLeft.get(donor.nodeId());
                double kw = Math.min(need, available);
                if (kw < MIN_KW) {
                    continue;
                }
                allocations.add(new PlannedAllocation(AllocationType.TRANSFER,
                        donor.nodeId(), receiver.nodeId(), Sim.round3(kw)));
                deficitLeft.put(receiver.nodeId(), need - kw);
                surplusLeft.put(donor.nodeId(), available - kw);
            }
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

        // 8. Excedente que sobrou carrega a bateria do proprio no
        for (NodeInput n : donors) {
            double left = surplusLeft.get(n.nodeId());
            double kw = Math.min(left, n.maxChargeKw());
            if (kw >= MIN_KW) {
                allocations.add(new PlannedAllocation(AllocationType.BATTERY_CHARGE,
                        n.nodeId(), n.nodeId(), Sim.round3(kw)));
            }
        }

        return new AllocationPlan(allocations, residual, unmet);
    }
}