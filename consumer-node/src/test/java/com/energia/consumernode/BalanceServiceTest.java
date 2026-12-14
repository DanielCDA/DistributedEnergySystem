package com.energia.consumernode;

import com.energia.common.NodeSnapshot;
import com.energia.common.Sim;
import com.energia.common.SimClock;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Testes do balanco do no. Nao precisam de Spring nem de base de dados:
 * o repositorio e simulado e o relogio e fixo numa hora simulada escolhida pelo teste.
 */
class BalanceServiceTest {

    private static NodeSnapshot snapshot(double hour, Device... devices) {
        DeviceRepository repository = mock(DeviceRepository.class);
        when(repository.findAll()).thenReturn(List.of(devices));
        return new BalanceService(repository, new SimClock(10, hour), "node-t", 3).snapshot();
    }

    private static Device generator(double kw) {
        Device d = new Device();
        d.setName("Gerador");
        d.setType(DeviceType.PRODUCTION);
        d.setProductionType(ProductionType.GENERATOR);
        d.setCapacityKw(kw);
        return d;
    }

    private static Device solar(double kw) {
        Device d = generator(kw);
        d.setName("Painel");
        d.setProductionType(ProductionType.SOLAR);
        return d;
    }

    private static Device consumer(double kw, int priority) {
        Device d = new Device();
        d.setName("Consumo");
        d.setType(DeviceType.CONSUMPTION);
        d.setPowerKw(kw);
        d.setPriority(priority);
        return d;
    }

    private static Device battery(double capacity, double stored, double minReserve, double charge, double discharge) {
        Device d = new Device();
        d.setName("Bateria");
        d.setType(DeviceType.STORAGE);
        d.setCapacityKwh(capacity);
        d.setStoredKwh(stored);
        d.setMinReserveKwh(minReserve);
        d.setChargeLimitKw(charge);
        d.setDischargeLimitKw(discharge);
        return d;
    }

    @Test
    void balancoEProducaoMenosConsumo() {
        NodeSnapshot s = snapshot(12, generator(8), consumer(3, 3));

        assertEquals(8.0, s.productionKw(), 0.001);
        assertEquals(3.0, s.consumptionKw(), 0.001);
        assertEquals(5.0, s.netKw(), 0.001);
    }

    @Test
    void consumoSoContaDentroDaJanelaHoraria() {
        Device forno = consumer(3, 3);
        forno.setUsageStartHour(18);
        forno.setUsageEndHour(22);

        assertEquals(0.0, snapshot(12, forno).consumptionKw(), 0.001);
        assertEquals(3.0, snapshot(19, forno).consumptionKw(), 0.001);
        assertEquals(0.0, snapshot(22, forno).consumptionKw(), 0.001); // o fim da janela e exclusivo
    }

    @Test
    void cicloDeUtilizacaoReduzOConsumoMedio() {
        Device frigorifico = consumer(2, 3);
        frigorifico.setDutyCycle(0.5);

        assertEquals(1.0, snapshot(12, frigorifico).consumptionKw(), 0.001);
    }

    @Test
    void dispositivoDesligadoNaoConta() {
        Device ac = consumer(1.5, 3);
        ac.setState(DeviceState.INACTIVE);
        Device painel = solar(4);
        painel.setState(DeviceState.INACTIVE);

        NodeSnapshot s = snapshot(12, ac, painel);

        assertEquals(0.0, s.consumptionKw(), 0.001);
        assertEquals(0.0, s.productionKw(), 0.001);
    }

    @Test
    void painelSolarSoProduzDeDia() {
        assertEquals(0.0, snapshot(0, solar(6)).productionKw(), 0.001);
        assertEquals(6.0, snapshot(12, solar(6)).productionKw(), 0.001); // pico ao meio-dia
    }

    @Test
    void dispositivoCortadoContaNoConsumoDesejadoMasNaoNoEfectivo() {
        Device cortado = consumer(3, 1);
        cortado.setState(DeviceState.SHED);

        NodeSnapshot s = snapshot(12, generator(2), cortado);

        assertEquals(3.0, s.consumptionKw(), 0.001);  // consumo desejado: o balanco nao oscila
        assertEquals(3.0, s.shedKw(), 0.001);
        assertEquals(-1.0, s.netKw(), 0.001);
        assertEquals(0.0, s.devices().stream()
                .filter(d -> d.type().equals("CONSUMPTION")).findFirst().orElseThrow().effectiveKw(), 0.001);
    }

    @Test
    void kWeKWhNaBateria_aDescargaEstaLimitadaPelaEnergiaDisponivel() {
        // 3 kWh guardados, reserva de 2 kWh: so 1 kWh e utilizavel, mesmo que a potencia maxima seja 5 kW.
        // Numa hora simulada, 1 kWh corresponde a 1 kW.
        NodeSnapshot s = snapshot(12, battery(10, 3, 2, 3, 5));

        assertEquals(1.0, s.storage().maxDischargeKw(), 0.001);
        assertEquals(1.0, s.storage().maxDischargeKw() * Sim.TICK_HOURS, 0.001);
    }

    @Test
    void descargaRespeitaOLimiteDePotenciaQuandoHaEnergiaDeSobra() {
        NodeSnapshot s = snapshot(12, battery(10, 9, 2, 3, 2)); // utilizavel 7 kWh, limite 2 kW

        assertEquals(2.0, s.storage().maxDischargeKw(), 0.001);
    }

    @Test
    void cargaRespeitaCapacidadeELimite() {
        assertEquals(3.0, snapshot(12, battery(10, 3, 2, 3, 2)).storage().maxChargeKw(), 0.001); // limite de 3 kW
        assertEquals(0.5, snapshot(12, battery(10, 9.5, 2, 3, 2)).storage().maxChargeKw(), 0.001); // so cabem 0,5 kWh
        assertEquals(0.0, snapshot(12, battery(10, 10, 2, 3, 2)).storage().maxChargeKw(), 0.001); // cheia
    }

    @Test
    void bateriaNaReservaMinimaNaoDescarrega() {
        NodeSnapshot s = snapshot(12, battery(10, 2, 2, 3, 2));

        assertEquals(0.0, s.storage().maxDischargeKw(), 0.001);
    }

    @Test
    void capacidadesDeVariasBateriasSomam() {
        NodeSnapshot s = snapshot(12, battery(10, 5, 1, 2, 2), battery(6, 3, 1, 1, 1));

        assertEquals(16.0, s.storage().capacityKwh(), 0.001);
        assertEquals(8.0, s.storage().storedKwh(), 0.001);
    }
}
