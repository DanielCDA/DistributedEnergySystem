package com.energia.coordinator;

import java.util.List;
import java.util.Map;

/**
 * A regra de alocacao. E uma interface para que seja facil trocar a regra
 * (por exemplo, usar a bateria antes dos excedentes dos outros nos).
 */
public interface AllocationPolicy {

    /**
     * @param nodes           o estado de cada no disponivel
     * @param centralGrantKw  quanta energia a central ja aceitou fornecer a cada no (kW)
     */
    AllocationPlan plan(List<NodeInput> nodes, Map<String, Double> centralGrantKw);
}