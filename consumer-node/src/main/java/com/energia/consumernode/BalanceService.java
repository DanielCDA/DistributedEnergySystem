package com.energia.consumernode;

import com.energia.common.NodeSnapshot;
import com.energia.common.NodeSnapshot.DeviceInfo;
import com.energia.common.NodeSnapshot.StorageInfo;
import com.energia.common.Sim;
import com.energia.common.SimClock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.List;

/**
 * Calcula o balanco local do no.
 * Potencia (kW) e o que se consome ou produz num instante.
 * Energia (kWh) = potencia x tempo; aqui, o tempo e 1 tick = 1 hora simulada.
 */
@Service
public class BalanceService {

    private final DeviceRepository repository;
    private final SimClock clock;
    private final String nodeId;
    private final int nodePriority;

    public BalanceService(DeviceRepository repository, SimClock clock,
                          @Value("${energia.node-id}") String nodeId,
                          @Value("${energia.node-priority}") int nodePriority) {
        this.repository = repository;
        this.clock = clock;
        this.nodeId = nodeId;
        this.nodePriority = nodePriority;
    }

    public NodeSnapshot snapshot() {
        double hour = clock.hourOfDay();

        double consumptionKw = 0;
        double productionKw = 0;
        double stored = 0;
        double capacity = 0;
        double minReserve = 0;
        double chargeLimit = 0;
        double dischargeLimit = 0;
        List<DeviceInfo> infos = new ArrayList<>();

        for (Device d : repository.findAll()) {
            boolean active = d.getState() == DeviceState.ACTIVE;
            double effective = 0;

            switch (d.getType()) {
                case CONSUMPTION -> {
                    if (active && ProfileRules.inWindow(d, hour)) {
                        effective = d.getPowerKw() * d.getDutyCycle();
                    }
                    consumptionKw += effective;
                }
                case PRODUCTION -> {
                    if (active) {
                        effective = d.getCapacityKw() * ProfileRules.productionFactor(d.getProductionType(), hour);
                    }
                    productionKw += effective;
                }
                case STORAGE -> {
                    if (active) {
                        stored += d.getStoredKwh();
                        capacity += d.getCapacityKwh();
                        minReserve += d.getMinReserveKwh();
                        chargeLimit += d.getChargeLimitKw();
                        dischargeLimit += d.getDischargeLimitKw();
                    }
                }
            }

            infos.add(new DeviceInfo(d.getId(), d.getName(), d.getType().name(), d.getState().name(),
                    Sim.round3(effective), d.getPriority()));
        }

        // Limites reais da bateria neste tick: potencia maxima e energia disponivel
        double freeKwh = Math.max(0, capacity - stored);
        double usableKwh = Math.max(0, stored - minReserve);
        double maxChargeKw = Math.min(chargeLimit, freeKwh / Sim.TICK_HOURS);
        double maxDischargeKw = Math.min(dischargeLimit, usableKwh / Sim.TICK_HOURS);

        StorageInfo storage = new StorageInfo(Sim.round3(stored), Sim.round3(capacity), Sim.round3(minReserve),
                Sim.round3(maxChargeKw), Sim.round3(maxDischargeKw));

        return new NodeSnapshot(nodeId, nodePriority, Sim.round3(hour),
                Sim.round3(productionKw), Sim.round3(consumptionKw), 0.0,
                Sim.round3(productionKw - consumptionKw),
                storage, infos);
    }
}
