package com.energia.consumernode;

import com.energia.common.SimClock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

/**
 * Faz a bateria seguir a ordem do Coordinator: de segundo a segundo, move a energia
 * correspondente ao ponto de operacao (kW) durante o tempo que passou (em horas simuladas).
 * Nunca desce da reserva minima nem passa da capacidade, e respeita os limites de carga e descarga.
 */
@Component
public class BatteryController {

    private final NodeControl control;
    private final DeviceRepository repository;
    private final SimClock clock;
    private long lastRunMillis = 0;

    public BatteryController(NodeControl control, DeviceRepository repository, SimClock clock) {
        this.control = control;
        this.repository = repository;
        this.clock = clock;
    }

    @Scheduled(fixedRate = 1000)
    @Transactional
    public void integrate() {
        long now = System.currentTimeMillis();
        long previous = lastRunMillis;
        lastRunMillis = now;
        if (previous == 0) {
            return;
        }

        double setpointKw = control.batterySetpointKw();
        if (Math.abs(setpointKw) < 0.001) {
            return;
        }

        double elapsedSeconds = Math.min((now - previous) / 1000.0, 5.0);
        double hours = elapsedSeconds / clock.secondsPerHour();   // horas simuladas que passaram
        double remaining = setpointKw * hours;                    // kWh a mover: positivo carrega, negativo descarrega

        List<Device> batteries = repository.findAll().stream()
                .filter(d -> d.getType() == DeviceType.STORAGE && d.getState() == DeviceState.ACTIVE)
                .toList();

        for (Device battery : batteries) {
            if (remaining > 0) {
                double room = Math.max(0, battery.getCapacityKwh() - battery.getStoredKwh());
                double moved = Math.min(remaining, Math.min(room, battery.getChargeLimitKw() * hours));
                battery.setStoredKwh(battery.getStoredKwh() + moved);
                remaining -= moved;
            } else if (remaining < 0) {
                double available = Math.max(0, battery.getStoredKwh() - battery.getMinReserveKwh());
                double moved = Math.min(-remaining, Math.min(available, battery.getDischargeLimitKw() * hours));
                battery.setStoredKwh(battery.getStoredKwh() - moved);
                remaining += moved;
            }
        }
        repository.saveAll(batteries);
    }
}
