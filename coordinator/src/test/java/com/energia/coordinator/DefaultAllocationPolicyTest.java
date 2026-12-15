package com.energia.coordinator;

import com.energia.common.AllocationType;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Testes da regra de alocacao. Nao precisam de Kafka nem de Spring: a regra e uma funcao pura. */
class DefaultAllocationPolicyTest {

    private final DefaultAllocationPolicy policy = new DefaultAllocationPolicy();

    private static NodeInput node(String id, int priority, double netKw) {
        return new NodeInput(id, priority, netKw, 0, 0);
    }

    /** Soma a potencia das alocacoes de um tipo que chegam a um no. */
    private static double receivedBy(AllocationPlan plan, AllocationType type, String toNodeId) {
        return plan.allocations().stream()
                .filter(a -> a.type() == type && a.toNodeId().equals(toNodeId))
                .mapToDouble(PlannedAllocation::powerKw)
                .sum();
    }

    private static double total(AllocationPlan plan, AllocationType type) {
        return plan.allocations().stream()
                .filter(a -> a.type() == type)
                .mapToDouble(PlannedAllocation::powerKw)
                .sum();
    }

    @Test
    void exemploDoEnunciado() {
        // Residencia A +5, Residencia B -3, Escola +4, Centro de saude -3 (prioridade 5)
        AllocationPlan plan = policy.plan(List.of(
                node("a", 3, 5),
                node("b", 3, -3),
                node("escola", 3, 4),
                node("centro", 5, -3)), Map.of());

        // Os excedentes (5 + 4 = 9 kW) vao todos para o Coordinator, que entrega 6 kW aos defices
        assertEquals(9.0, total(plan, AllocationType.SURPLUS_TO_COORDINATOR), 0.001);
        assertEquals(6.0, total(plan, AllocationType.COORDINATOR_SUPPLY), 0.001);
        assertEquals(3.0, receivedBy(plan, AllocationType.COORDINATOR_SUPPLY, "centro"), 0.001);
        assertEquals(3.0, receivedBy(plan, AllocationType.COORDINATOR_SUPPLY, "b"), 0.001);
        assertTrue(plan.residualKw().isEmpty());
        assertTrue(plan.unmetKw().isEmpty());
        assertEquals(0.0, total(plan, AllocationType.LOAD_SHEDDING), 0.001);
    }

    @Test
    void prioridadeDecideQuemFicaSemEnergia() {
        // Ha 5 kW de excedente para dois nos que precisam de 4 kW cada
        AllocationPlan plan = policy.plan(List.of(
                node("doador", 3, 5),
                node("alta", 5, -4),
                node("baixa", 2, -4)), Map.of());

        assertEquals(4.0, receivedBy(plan, AllocationType.COORDINATOR_SUPPLY, "alta"), 0.001);
        assertEquals(1.0, receivedBy(plan, AllocationType.COORDINATOR_SUPPLY, "baixa"), 0.001);
        assertEquals(3.0, plan.unmetKw().get("baixa"), 0.001);
        assertTrue(!plan.unmetKw().containsKey("alta"));
        assertEquals(3.0, receivedBy(plan, AllocationType.LOAD_SHEDDING, "baixa"), 0.001);
    }

    @Test
    void centralCobreOQueFalta() {
        AllocationPlan plan = policy.plan(List.of(
                node("doador", 3, 5),
                node("alta", 5, -4),
                node("baixa", 2, -4)), Map.of("baixa", 3.0));

        assertEquals(3.0, receivedBy(plan, AllocationType.CENTRAL_SUPPLY, "baixa"), 0.001);
        assertEquals(3.0, plan.residualKw().get("baixa"), 0.001);   // o que era preciso pedir
        assertTrue(plan.unmetKw().isEmpty());                       // e a central cobriu tudo
    }

    @Test
    void bateriaEUsadaAntesDaCentral() {
        AllocationPlan plan = policy.plan(List.of(
                new NodeInput("casa", 3, -2, 0, 1.5)), Map.of());

        assertEquals(1.5, receivedBy(plan, AllocationType.BATTERY_DISCHARGE, "casa"), 0.001);
        assertEquals(0.5, plan.residualKw().get("casa"), 0.001);
        assertEquals(0.5, plan.unmetKw().get("casa"), 0.001);
    }

    @Test
    void excedenteCarregaABateria() {
        AllocationPlan plan = policy.plan(List.of(
                new NodeInput("casa", 3, 3, 2, 0)), Map.of());

        assertEquals(2.0, receivedBy(plan, AllocationType.BATTERY_CHARGE, "casa"), 0.001);
    }

    @Test
    void todoOExcedenteVaiParaOCoordinatorMesmoSemDefices() {
        AllocationPlan plan = policy.plan(List.of(
                node("a", 3, 2),
                node("b", 3, 1.5)), Map.of());

        assertEquals(2.0, plan.allocations().stream()
                .filter(a -> a.type() == AllocationType.SURPLUS_TO_COORDINATOR && a.fromNodeId().equals("a")
                        && a.toNodeId().equals(DefaultAllocationPolicy.COORDINATOR))
                .mapToDouble(PlannedAllocation::powerKw).sum(), 0.001);
        assertEquals(3.5, total(plan, AllocationType.SURPLUS_TO_COORDINATOR), 0.001);
        assertEquals(0.0, total(plan, AllocationType.COORDINATOR_SUPPLY), 0.001);
    }

    @Test
    void sobraDoCoordinatorCarregaBateriaDeOutroNo() {
        // "solar" tem excedente e nao tem bateria; "casa" esta equilibrada e tem bateria
        AllocationPlan plan = policy.plan(List.of(
                new NodeInput("solar", 3, 4, 0, 0),
                new NodeInput("casa", 3, 0, 1.5, 0)), Map.of());

        assertEquals(4.0, total(plan, AllocationType.SURPLUS_TO_COORDINATOR), 0.001);
        assertEquals(1.5, receivedBy(plan, AllocationType.BATTERY_CHARGE, "casa"), 0.001);
    }

    @Test
    void redeEquilibradaNaoGeraAlocacoes() {
        AllocationPlan plan = policy.plan(List.of(
                node("a", 3, 0),
                node("b", 3, 0.0005)), Map.of());

        assertTrue(plan.allocations().isEmpty());
        assertTrue(plan.residualKw().isEmpty());
        assertTrue(plan.unmetKw().isEmpty());
    }
}