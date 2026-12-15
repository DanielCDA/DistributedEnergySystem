package com.energia.coordinator;

import com.energia.common.EventTypes;
import com.energia.common.PlanConfirmation;
import com.energia.common.SimClock;
import com.energia.common.Topics;
import com.energia.common.AllocationType;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** O que acontece ao plano e as alocacoes quando um no cai e quando volta. */
class AllocationServiceFailureTest {

    private final GlobalState state = new GlobalState();
    private final CoordinatorPublisher publisher = mock(CoordinatorPublisher.class);
    private final AllocationRepository repository = mock(AllocationRepository.class);
    private final AllocationService service = new AllocationService(state, new DefaultAllocationPolicy(),
            new CentralLedger(), mock(CentralClient.class), publisher, repository,
            mock(OperationLogService.class), new SimClock(10, 12));

    private long seq = 1000;

    private void node(String id, int priority, double production, double consumption) {
        state.apply(id, ++seq, SampleData.snapshot(id, priority, production, consumption));
    }

    private static Allocation row(String id, String from, String to, AllocationStatus status) {
        Allocation a = new Allocation();
        a.setAllocationId(id);
        a.setFromNodeId(from);
        a.setToNodeId(to);
        a.setStatus(status);
        return a;
    }

    @Test
    void noIndisponivelCancelaApenasAsSuasAlocacoes() {
        node("a", 3, 5, 0);
        Allocation comA1 = row("alloc-1", "a", "b", AllocationStatus.PROPOSED);
        Allocation semA = row("alloc-2", "c", "d", AllocationStatus.CONFIRMED);
        Allocation comA2 = row("alloc-3", "b", "a", AllocationStatus.CONFIRMED);
        when(repository.findByStatusIn(anyCollection())).thenReturn(List.of(comA1, semA, comA2));

        int cancelled = service.onNodeUnavailable("a");

        assertEquals(2, cancelled);
        assertEquals(AllocationStatus.CANCELLED, comA1.getStatus());
        assertEquals(AllocationStatus.CANCELLED, comA2.getStatus());
        assertEquals(AllocationStatus.CONFIRMED, semA.getStatus());
        assertEquals("UNAVAILABLE", state.get("a").getStatus());
    }

    @Test
    void oPlanoSeguinteJaNaoIncluiONoCaido() {
        node("a", 3, 5, 0);   // +5, excedente
        node("b", 3, 0, 3);   // -3, defice
        node("c", 3, 4, 0);   // +4, excedente

        service.evaluate();
        verify(publisher, times(3)).publish(eq(Topics.ALLOCATION), anyString(),
                eq(EventTypes.ALLOCATION_PROPOSED), anyMap(), isNull());
        // O excedente de a vai para o Coordinator, que o entrega a b
        assertTrue(service.view().allocations().stream().anyMatch(p ->
                p.type() == AllocationType.SURPLUS_TO_COORDINATOR && p.fromNodeId().equals("a")));
        assertTrue(service.view().allocations().stream().anyMatch(p ->
                p.type() == AllocationType.COORDINATOR_SUPPLY && p.toNodeId().equals("b")));

        clearInvocations(publisher);
        service.onNodeUnavailable("a");
        service.evaluate();

        // Plano novo so para b e c: o excedente vem agora so de c
        verify(publisher, times(2)).publish(eq(Topics.ALLOCATION), anyString(),
                eq(EventTypes.ALLOCATION_PROPOSED), anyMap(), isNull());
        verify(publisher, never()).publish(eq(Topics.ALLOCATION), eq("a"), any(), any(), any());
        assertEquals(List.of("b", "c"), service.view().participants());
        assertTrue(service.view().allocations().stream().anyMatch(p ->
                p.type() == AllocationType.SURPLUS_TO_COORDINATOR && p.fromNodeId().equals("c")));
        assertTrue(service.view().allocations().stream().anyMatch(p ->
                p.type() == AllocationType.COORDINATOR_SUPPLY && p.toNodeId().equals("b")));
        assertTrue(service.view().allocations().stream().noneMatch(p ->
                p.fromNodeId().equals("a") || p.toNodeId().equals("a")));
    }

    @Test
    void noQueVoltaEIncluidoNoPlanoSeguinte() {
        node("a", 3, 5, 0);
        node("b", 3, 0, 3);
        service.evaluate();
        service.onNodeUnavailable("a");
        service.evaluate();
        assertEquals(List.of("b"), service.view().participants());

        GlobalState.Result result = state.apply("a", ++seq, SampleData.snapshot("a", 3, 5, 0));
        service.evaluate();

        assertEquals(GlobalState.Result.RECOVERED, result);
        assertEquals(List.of("a", "b"), service.view().participants());
    }

    @Test
    void confirmacaoTardiaDeUmPlanoCanceladoEIgnorada() {
        node("a", 3, 5, 0);
        node("b", 3, 0, 3);
        service.evaluate();
        long oldVersion = service.view().planVersion();

        service.onNodeUnavailable("a");
        service.evaluate(); // plano novo, so com b
        service.onConfirmation(new PlanConfirmation(oldVersion, "b", true, ""));

        assertEquals(oldVersion < service.view().planVersion(), true);
        assertTrue(service.view().confirmedBy().isEmpty());
        assertEquals("PROPOSED", service.view().status());
    }

    @Test
    void planoNovoConfirmaQuandoTodosOsParticipantesConfirmam() {
        node("b", 3, 0, 3);
        node("c", 3, 4, 0);
        service.evaluate();
        long version = service.view().planVersion();

        service.onConfirmation(new PlanConfirmation(version, "b", true, ""));
        assertEquals("PROPOSED", service.view().status()); // falta o c

        service.onConfirmation(new PlanConfirmation(version, "c", true, ""));
        assertEquals("CONFIRMED", service.view().status());
    }

    @Test
    void planoOndeOParticipanteCaiFicaCancelado() {
        node("a", 3, 5, 0);
        node("b", 3, 0, 3);
        service.evaluate();

        service.onNodeUnavailable("b");

        assertEquals("CANCELLED", service.view().status());
    }
}
