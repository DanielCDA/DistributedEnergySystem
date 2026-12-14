package com.energia.coordinator;

import com.energia.common.EventTypes;
import com.energia.common.Topics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** Deteccao de nos indisponiveis: limite de 6 segundos sem sinais. */
class FailureDetectorTest {

    private static final long NOW = 1_000_000L;

    private final GlobalState state = new GlobalState();
    private final AllocationService allocationService = mock(AllocationService.class);
    private final CoordinatorPublisher publisher = mock(CoordinatorPublisher.class);
    private final OperationLogService operations = mock(OperationLogService.class);
    private final FailureDetector detector = new FailureDetector(state, allocationService, publisher, operations);

    @BeforeEach
    void setUp() {
        state.apply("node-a", 1, SampleData.snapshot("node-a", 3, 5, 0));
        // O AllocationService real marca o no como UNAVAILABLE; aqui imita-se esse efeito
        doAnswer(i -> {
            state.get(i.<String>getArgument(0)).setStatus("UNAVAILABLE");
            return 2;
        }).when(allocationService).onNodeUnavailable(anyString());
    }

    private void lastSeen(long millisAgo) {
        state.get("node-a").setLastSeenMillis(NOW - millisAgo);
    }

    @Test
    void noComSinaisRecentesNaoEDeclarado() {
        lastSeen(3000);

        detector.check(NOW);

        verify(allocationService, never()).onNodeUnavailable(anyString());
        assertEquals("AVAILABLE", state.get("node-a").getStatus());
    }

    @Test
    void noSemSinaisHaMaisDeSeisSegundosEDeclaradoIndisponivel() {
        lastSeen(7000);

        detector.check(NOW);

        verify(allocationService).onNodeUnavailable("node-a");
        verify(publisher).publish(eq(Topics.HEALTH), eq("node-a"), eq(EventTypes.NODE_UNAVAILABLE), anyMap(), isNull());
        verify(operations).log(eq("NODE_UNAVAILABLE"), eq("node-a"), contains("2 alocacoes canceladas"));
        assertEquals("UNAVAILABLE", state.get("node-a").getStatus());
    }

    @Test
    void oLimiteSao6000Milissegundos() {
        lastSeen(6000);
        detector.check(NOW);
        verify(allocationService, never()).onNodeUnavailable(anyString()); // exactamente 6 s: ainda nao

        lastSeen(6001);
        detector.check(NOW);
        verify(allocationService).onNodeUnavailable("node-a");              // acima de 6 s: sim
    }

    @Test
    void naoAnunciaDuasVezesOMesmoNo() {
        lastSeen(9000);

        detector.check(NOW);
        detector.check(NOW + 1000);
        detector.check(NOW + 2000);

        verify(allocationService, times(1)).onNodeUnavailable("node-a");
        verify(publisher, times(1)).publish(eq(Topics.HEALTH), eq("node-a"),
                eq(EventTypes.NODE_UNAVAILABLE), anyMap(), isNull());
    }

    @Test
    void heartbeatsMantemONoDisponivel() {
        lastSeen(7000);
        state.touch("node-a"); // chegou um heartbeat

        detector.check(System.currentTimeMillis());

        verify(allocationService, never()).onNodeUnavailable(anyString());
    }

    @Test
    void soOsNosSemSinaisSaoDeclarados() {
        state.apply("node-b", 1, SampleData.snapshot("node-b", 3, 0, 3));
        lastSeen(8000);
        state.get("node-b").setLastSeenMillis(NOW - 1000);

        detector.check(NOW);

        verify(allocationService).onNodeUnavailable("node-a");
        verify(allocationService, never()).onNodeUnavailable("node-b");
    }
}
