package com.energia.coordinator;

import com.energia.common.EventEnvelope;
import com.energia.common.EventTypes;
import com.energia.common.Json;
import com.energia.common.NodeSnapshot;
import com.energia.common.Topics;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** Duplicados, atrasados, ordem e deteccao de excedentes e deficits. */
class TelemetryProcessorTest {

    private final ProcessorFixture f = new ProcessorFixture();

    @Test
    void duplicadoEIgnorado() {
        String json = SampleData.telemetry("node-a", 100, SampleData.snapshot("node-a", 3, 8, 3));

        f.processor.process(json);
        f.processor.process(json); // exactamente o mesmo evento (mesmo eventId), como num reenvio

        assertEquals(1L, f.processor.metrics().get("processed"));
        assertEquals(1L, f.processor.metrics().get("duplicatesDiscarded"));
        verify(f.operations).log(eq("DUPLICATE_DISCARDED"), eq("node-a"), anyString());
    }

    @Test
    void duplicadoNaoVoltaAAnunciarOExcedente() {
        String json = SampleData.telemetry("node-a", 100, SampleData.snapshot("node-a", 3, 8, 3));

        f.processor.process(json);
        f.processor.process(json);

        verify(f.publisher, times(1)).publish(eq(Topics.MARKET), eq("node-a"),
                eq(EventTypes.SURPLUS_DETECTED), anyMap(), isNull());
    }

    @Test
    void telemetriaDeNoEliminadoEIgnorada() {
        f.state.remove("node-a");

        f.processor.process(SampleData.telemetry("node-a", 100, SampleData.snapshot("node-a", 3, 8, 3)));

        assertEquals(1L, f.processor.metrics().get("removedIgnored"));
        assertEquals(0L, f.processor.metrics().get("processed"));
        assertEquals(null, f.state.get("node-a"));
        verify(f.publisher, never()).publish(anyString(), anyString(), anyString(), anyMap(), isNull());
    }

    @Test
    void atrasadoEDescartadoEOEstadoNaoMuda() {
        f.processor.process(SampleData.telemetry("node-a", 100, SampleData.snapshot("node-a", 3, 8, 3)));
        // evento novo (eventId diferente) mas com sequence mais antiga: chegou atrasado
        f.processor.process(SampleData.telemetry("node-a", 50, SampleData.snapshot("node-a", 3, 1, 0)));

        assertEquals(1L, f.processor.metrics().get("staleDiscarded"));
        assertEquals(8.0, f.state.get("node-a").getSnapshot().productionKw(), 0.001);
        verify(f.operations).log(eq("STALE_DISCARDED"), eq("node-a"), anyString());
    }

    @Test
    void foraDeOrdemFicaComOMaisRecente() {
        // chegam as sequences 1, 3, 2: a 2 ja e atrasada porque a 3 foi vista
        f.processor.process(SampleData.telemetry("node-a", 1, SampleData.snapshot("node-a", 3, 1, 0)));
        f.processor.process(SampleData.telemetry("node-a", 3, SampleData.snapshot("node-a", 3, 3, 0)));
        f.processor.process(SampleData.telemetry("node-a", 2, SampleData.snapshot("node-a", 3, 2, 0)));

        assertEquals(3, f.state.get("node-a").getLastSequence());
        assertEquals(3.0, f.state.get("node-a").getSnapshot().productionKw(), 0.001);
        assertEquals(1L, f.processor.metrics().get("staleDiscarded"));
        assertEquals(2L, f.processor.metrics().get("processed"));
    }

    @Test
    void atrasadoDeUmNoNaoAfectaOutroNo() {
        f.processor.process(SampleData.telemetry("node-a", 1000, SampleData.snapshot("node-a", 3, 8, 3)));
        f.processor.process(SampleData.telemetry("node-b", 5, SampleData.snapshot("node-b", 3, 2, 5)));

        assertEquals(0L, f.processor.metrics().get("staleDiscarded"));
        assertEquals(2, f.state.all().size());
    }

    @Test
    void excedenteGeraSurplusEOferta() {
        f.processor.process(SampleData.telemetry("node-a", 1, SampleData.snapshot("node-a", 3, 8, 3)));

        verify(f.publisher).publish(eq(Topics.MARKET), eq("node-a"), eq(EventTypes.SURPLUS_DETECTED), anyMap(), isNull());
        verify(f.publisher).publish(eq(Topics.MARKET), eq("node-a"), eq(EventTypes.OFFER_CREATED), anyMap(), isNull());
    }

    @Test
    void deficeGeraDeficitEPedido() {
        f.processor.process(SampleData.telemetry("node-b", 1, SampleData.snapshot("node-b", 3, 2, 5)));

        verify(f.publisher).publish(eq(Topics.MARKET), eq("node-b"), eq(EventTypes.DEFICIT_DETECTED), anyMap(), isNull());
        verify(f.publisher).publish(eq(Topics.MARKET), eq("node-b"), eq(EventTypes.REQUEST_CREATED), anyMap(), isNull());
    }

    @Test
    void semMudancaNaoVoltaAAnunciar() {
        f.processor.process(SampleData.telemetry("node-a", 1, SampleData.snapshot("node-a", 3, 8, 3)));
        f.processor.process(SampleData.telemetry("node-a", 2, SampleData.snapshot("node-a", 3, 8, 3))); // igual

        verify(f.publisher, times(1)).publish(eq(Topics.MARKET), eq("node-a"),
                eq(EventTypes.SURPLUS_DETECTED), anyMap(), isNull());
    }

    @Test
    void mudancaDeSituacaoAnunciaDeNovo() {
        f.processor.process(SampleData.telemetry("node-a", 1, SampleData.snapshot("node-a", 3, 8, 3)));  // +5
        f.processor.process(SampleData.telemetry("node-a", 2, SampleData.snapshot("node-a", 3, 1, 4)));  // -3

        verify(f.publisher).publish(eq(Topics.MARKET), eq("node-a"), eq(EventTypes.DEFICIT_DETECTED), anyMap(), isNull());
    }

    @Test
    void eventoQueFalhaNaoFicaMarcadoComoProcessado() {
        // Payload invalido: o processamento falha. Como o eventId so e marcado no fim,
        // o Kafka pode reentregar o evento e ele nao e confundido com um duplicado.
        Map<String, Object> bad = Map.of("nodeId", "node-a", "storage", "isto-nao-e-um-objecto");
        EventEnvelope broken = new EventEnvelope("evt-1", EventTypes.NODE_STATE, "node-a", 1,
                Instant.now().toString(), null, bad);

        assertThrows(RuntimeException.class, () -> f.processor.process(Json.toJson(broken)));
        verify(f.deduplication, never()).markProcessed("evt-1");

        NodeSnapshot good = SampleData.snapshot("node-a", 3, 8, 3);
        EventEnvelope retry = new EventEnvelope("evt-1", EventTypes.NODE_STATE, "node-a", 1,
                Instant.now().toString(), null, Json.toMap(good));
        f.processor.process(Json.toJson(retry));

        assertEquals(1L, f.processor.metrics().get("processed"));
        assertEquals(0L, f.processor.metrics().get("duplicatesDiscarded"));
    }

    @Test
    void noQueVoltaDepoisDeIndisponivelEAnunciadoOutraVez() {
        f.processor.process(SampleData.telemetry("node-a", 1, SampleData.snapshot("node-a", 3, 8, 3)));
        f.state.get("node-a").setStatus("UNAVAILABLE");

        f.processor.process(SampleData.telemetry("node-a", 2, SampleData.snapshot("node-a", 3, 8, 3)));

        assertEquals("AVAILABLE", f.state.get("node-a").getStatus());
        verify(f.publisher).publish(eq(Topics.HEALTH), eq("node-a"), eq(EventTypes.NODE_RECOVERED), anyMap(), isNull());
        verify(f.operations).log(eq("NODE_RECOVERED"), eq("node-a"), anyString());
        // voltou ao mesmo balanco, mas anuncia-se outra vez para o mercado o ver
        verify(f.publisher, times(2)).publish(eq(Topics.MARKET), eq("node-a"),
                eq(EventTypes.SURPLUS_DETECTED), anyMap(), isNull());
    }
}
