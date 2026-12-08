package com.energia.central;

import com.energia.common.CentralGrant;
import com.energia.common.Sim;
import com.energia.common.SimClock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Estado da Production and Reserve Central.
 *
 * Em cada tick (1 hora simulada) a central tem: uma producao (potencia x 1 h), uma reserva
 * armazenada e um limite de fornecimento. Fornece primeiro a producao do tick e depois a
 * reserva acima da reserva minima, sem nunca ultrapassar o limite de fornecimento.
 * No fim de cada tick, a producao que sobrou recarrega a reserva.
 *
 * Os pedidos sao idempotentes: o mesmo requestId recebe sempre a mesma resposta.
 */
@Component
public class CentralState {

    private final SimClock clock;
    private final double productionCapacityKw;
    private final double productionLoadFactor;
    private final double storageCapacityKwh;
    private final double minReserveKwh;
    private final double supplyLimitKw;

    private double storedKwh;
    private long currentTick = Long.MIN_VALUE;
    private double grantedThisTickKwh;
    private double productionThisTickKwh;

    private final Map<String, CentralGrant> processed = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CentralGrant> eldest) {
            return size() > 1000;
        }
    };

    public CentralState(SimClock clock,
                        @Value("${central.production-capacity-kw}") double productionCapacityKw,
                        @Value("${central.production-load-factor}") double productionLoadFactor,
                        @Value("${central.storage-capacity-kwh}") double storageCapacityKwh,
                        @Value("${central.stored-kwh}") double storedKwh,
                        @Value("${central.min-reserve-kwh}") double minReserveKwh,
                        @Value("${central.supply-limit-kw}") double supplyLimitKw) {
        this.clock = clock;
        this.productionCapacityKw = productionCapacityKw;
        this.productionLoadFactor = productionLoadFactor;
        this.storageCapacityKwh = storageCapacityKwh;
        this.storedKwh = storedKwh;
        this.minReserveKwh = minReserveKwh;
        this.supplyLimitKw = supplyLimitKw;
    }

    private double productionKw() {
        return productionCapacityKw * productionLoadFactor;
    }

    /** Avanca para o tick actual: recarrega a reserva com a producao que sobrou e zera os contadores. */
    @Scheduled(fixedRate = 1000)
    public synchronized void refresh() {
        long tick = clock.tickIndex();
        if (tick == currentTick) {
            return;
        }
        if (currentTick != Long.MIN_VALUE) {
            double unused = Math.max(0, productionThisTickKwh - grantedThisTickKwh);
            storedKwh = Math.min(storageCapacityKwh, storedKwh + unused);
        }
        currentTick = tick;
        grantedThisTickKwh = 0;
        productionThisTickKwh = productionKw() * Sim.TICK_HOURS;
    }

    public synchronized CentralGrant supply(String requestId, String nodeId, double requestedKwh) {
        CentralGrant previous = processed.get(requestId);
        if (previous != null) {
            return previous;
        }
        refresh();

        double limitLeft = Math.max(0, supplyLimitKw * Sim.TICK_HOURS - grantedThisTickKwh);
        double productionLeft = Math.max(0, productionThisTickKwh - grantedThisTickKwh);
        double usableStorage = Math.max(0, storedKwh - minReserveKwh);

        double granted = Math.max(0, Math.min(requestedKwh, Math.min(limitLeft, productionLeft + usableStorage)));
        double fromProduction = Math.min(granted, productionLeft);
        double fromStorage = granted - fromProduction;

        storedKwh -= fromStorage;
        grantedThisTickKwh += granted;

        CentralGrant grant = new CentralGrant(requestId, nodeId, Sim.round3(requestedKwh), Sim.round3(granted),
                Sim.round3(requestedKwh - granted), Sim.round3(fromProduction), Sim.round3(fromStorage));
        processed.put(requestId, grant);
        return grant;
    }

    public synchronized Map<String, Object> view() {
        refresh();
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("tick", currentTick);
        view.put("productionCapacityKw", productionCapacityKw);
        view.put("productionKw", Sim.round3(productionKw()));
        view.put("supplyLimitKw", supplyLimitKw);
        view.put("grantedThisTickKwh", Sim.round3(grantedThisTickKwh));
        view.put("storedKwh", Sim.round3(storedKwh));
        view.put("storageCapacityKwh", storageCapacityKwh);
        view.put("minReserveKwh", minReserveKwh);
        view.put("usableStorageKwh", Sim.round3(Math.max(0, storedKwh - minReserveKwh)));
        return view;
    }
}
