package com.energia.coordinator;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Estado global: ordem por no (sequence) e recuperacao de nos. */
class GlobalStateTest {

    private final GlobalState state = new GlobalState();

    @Test
    void primeiroEventoRegistaOnoDepoisActualiza() {
        assertEquals(GlobalState.Result.NEW_NODE, state.apply("a", 1, SampleData.snapshot("a", 3, 5, 0)));
        assertEquals(GlobalState.Result.UPDATED, state.apply("a", 2, SampleData.snapshot("a", 3, 6, 0)));
    }

    @Test
    void eventoComSequenceIgualOuMenorEDescartado() {
        state.apply("a", 10, SampleData.snapshot("a", 3, 5, 0));

        assertEquals(GlobalState.Result.STALE, state.apply("a", 10, SampleData.snapshot("a", 3, 99, 0)));
        assertEquals(GlobalState.Result.STALE, state.apply("a", 5, SampleData.snapshot("a", 3, 99, 0)));
        assertEquals(5.0, state.get("a").getSnapshot().productionKw(), 0.001); // o estado nao foi alterado
        assertEquals(10, state.get("a").getLastSequence());
    }

    @Test
    void sequencesSaoIndependentesEntreNos() {
        state.apply("a", 1000, SampleData.snapshot("a", 3, 5, 0));

        assertEquals(GlobalState.Result.NEW_NODE, state.apply("b", 1, SampleData.snapshot("b", 3, 2, 0)));
    }

    @Test
    void noIndisponivelRecuperaQuandoEnviaTelemetriaNova() {
        state.apply("a", 1, SampleData.snapshot("a", 3, 5, 0));
        state.get("a").setStatus("UNAVAILABLE");

        assertEquals(GlobalState.Result.RECOVERED, state.apply("a", 2, SampleData.snapshot("a", 3, 5, 0)));
        assertEquals("AVAILABLE", state.get("a").getStatus());
    }

    @Test
    void heartbeatSoNaoRecuperaUmNoIndisponivel() {
        state.apply("a", 1, SampleData.snapshot("a", 3, 5, 0));
        state.get("a").setStatus("UNAVAILABLE");

        state.touch("a");

        assertEquals("UNAVAILABLE", state.get("a").getStatus()); // so a telemetria nova (estado actual) o recupera
    }

    @Test
    void heartbeatDeNoDesconhecidoNaoCriaNada() {
        state.touch("fantasma");

        assertEquals(0, state.all().size());
    }

    @Test
    void noEliminadoNaoVoltaAAparecer() {
        state.apply("a", 1, SampleData.snapshot("a", 3, 5, 0));

        state.remove("a");

        assertEquals(0, state.all().size());
        // o contentor continua a correr e a enviar telemetria nova: e ignorada
        assertEquals(GlobalState.Result.REMOVED, state.apply("a", 2, SampleData.snapshot("a", 3, 5, 0)));
        state.touch("a");
        assertEquals(0, state.all().size());
    }

    @Test
    void noReadmitidoVoltaComATelemetriaSeguinte() {
        state.apply("a", 1, SampleData.snapshot("a", 3, 5, 0));
        state.remove("a");

        state.readmit("a");

        assertEquals(GlobalState.Result.NEW_NODE, state.apply("a", 2, SampleData.snapshot("a", 3, 5, 0)));
    }
}
