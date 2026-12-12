package com.energia.consumernode;

import com.energia.common.EventTypes;
import com.energia.common.SimClock;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Corta consumo de menor prioridade quando falta energia (energia nao satisfeita).
 *
 * Recebe a potencia total a cortar e escolhe dispositivos inteiros, do de menor prioridade para o de
 * maior, ate cobrir essa potencia. Os cortados passam a SHED; os que ja nao e preciso cortar voltam a ACTIVE.
 */
@Component
public class LoadShedder {

    private final DeviceRepository repository;
    private final SimClock clock;
    private final NodePublisher publisher;

    public LoadShedder(DeviceRepository repository, SimClock clock, NodePublisher publisher) {
        this.repository = repository;
        this.clock = clock;
        this.publisher = publisher;
    }

    @Transactional
    public void apply(double shedKw) {
        double hour = clock.hourOfDay();
        boolean changed = false;

        List<Device> candidates = new ArrayList<>();
        for (Device d : repository.findAll()) {
            if (d.getType() != DeviceType.CONSUMPTION) {
                continue;
            }
            boolean cuttable = d.getState() == DeviceState.ACTIVE || d.getState() == DeviceState.SHED;
            if (!cuttable) {
                continue;
            }
            if (demandKw(d, hour) > 0) {
                candidates.add(d);
            } else if (d.getState() == DeviceState.SHED) {
                // Fora da janela de utilizacao nao ha nada a cortar: nao o deixar preso em SHED
                d.setState(DeviceState.ACTIVE);
                repository.save(d);
                changed = true;
            }
        }

        // Menor prioridade primeiro; em caso de empate, o de menor id
        candidates.sort(Comparator.comparingInt(Device::getPriority).thenComparing(Device::getId));

        double remaining = shedKw;
        for (Device d : candidates) {
            boolean mustShed = remaining > 0.001;
            if (mustShed) {
                remaining -= demandKw(d, hour);
            }
            DeviceState target = mustShed ? DeviceState.SHED : DeviceState.ACTIVE;
            if (d.getState() != target) {
                d.setState(target);
                repository.save(d);
                changed = true;
            }
        }

        if (changed) {
            publisher.publishState(EventTypes.CONSUMPTION_UPDATED);
        }
    }

    private double demandKw(Device d, double hour) {
        return ProfileRules.inWindow(d, hour) ? d.getPowerKw() * d.getDutyCycle() : 0;
    }
}
