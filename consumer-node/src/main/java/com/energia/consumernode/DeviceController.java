package com.energia.consumernode;

import com.energia.common.EventTypes;
import com.energia.common.NodeSnapshot;
import com.energia.common.SimClock;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Map;

/**
 * Gestao dinamica dos dispositivos: adicionar, remover, activar, desactivar e configurar,
 * sem alterar codigo nem reiniciar. Cada alteracao publica o novo estado no Kafka.
 */
@RestController
@RequestMapping("/api")
public class DeviceController {

    private final DeviceRepository repository;
    private final NodePublisher publisher;
    private final BalanceService balanceService;
    private final SimClock clock;

    public DeviceController(DeviceRepository repository, NodePublisher publisher,
                            BalanceService balanceService, SimClock clock) {
        this.repository = repository;
        this.publisher = publisher;
        this.balanceService = balanceService;
        this.clock = clock;
    }

    @GetMapping("/devices")
    public List<Device> list() {
        return repository.findAll();
    }

    @PostMapping("/devices")
    @ResponseStatus(HttpStatus.CREATED)
    public Device create(@RequestBody Device body) {
        body.setId(null);
        validate(body);
        Device saved = repository.save(body);
        publisher.publishState(eventTypeFor(saved.getType()));
        return saved;
    }

    @PutMapping("/devices/{id}")
    public Device update(@PathVariable Long id, @RequestBody Device body) {
        Device existing = find(id);
        body.setId(id);
        // O estado muda pelos endpoints activate/deactivate (ou pelo corte do Coordinator), nao por aqui:
        // sem isto, um PUT sem "state" voltava a ligar um dispositivo desligado ou cortado.
        body.setState(existing.getState());
        // A energia guardada e gerida pelo BatteryController; um PUT nao deve sobrepor-se a ele.
        if (existing.getType() == DeviceType.STORAGE && body.getType() == DeviceType.STORAGE) {
            body.setStoredKwh(existing.getStoredKwh());
        }
        validate(body);
        Device saved = repository.save(body);
        publisher.publishState(eventTypeFor(saved.getType()));
        return saved;
    }

    @PostMapping("/devices/{id}/activate")
    public Device activate(@PathVariable Long id) {
        return changeState(id, DeviceState.ACTIVE);
    }

    @PostMapping("/devices/{id}/deactivate")
    public Device deactivate(@PathVariable Long id) {
        return changeState(id, DeviceState.INACTIVE);
    }

    @DeleteMapping("/devices/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable Long id) {
        Device device = find(id);
        repository.delete(device);
        publisher.publishState(eventTypeFor(device.getType()));
    }

    @GetMapping("/balance")
    public NodeSnapshot balance() {
        return balanceService.snapshot();
    }

    /** Define a hora simulada deste no (negativo = relogio em movimento). */
    @PostMapping("/sim/hour")
    public Map<String, Object> setHour(@RequestParam double value) {
        if (value >= 24) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A hora tem de ser menor que 24");
        }
        clock.setFixedHour(value);
        publisher.publishState(EventTypes.NODE_STATE);
        return Map.of("fixedHour", clock.fixedHour(), "currentHour", clock.hourOfDay());
    }

    private Device changeState(Long id, DeviceState state) {
        Device device = find(id);
        device.setState(state);
        Device saved = repository.save(device);
        publisher.publishState(eventTypeFor(saved.getType()));
        return saved;
    }

    private Device find(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dispositivo nao encontrado"));
    }

    private String eventTypeFor(DeviceType type) {
        return switch (type) {
            case CONSUMPTION -> EventTypes.CONSUMPTION_UPDATED;
            case PRODUCTION -> EventTypes.PRODUCTION_UPDATED;
            case STORAGE -> EventTypes.STORAGE_UPDATED;
        };
    }

    private void validate(Device d) {
        if (d.getName() == null || d.getName().isBlank()) {
            bad("O nome e obrigatorio");
        }
        if (d.getType() == null) {
            bad("O tipo e obrigatorio (CONSUMPTION, PRODUCTION ou STORAGE)");
        }
        if (d.getState() == null) {
            d.setState(DeviceState.ACTIVE);
        }
        switch (d.getType()) {
            case CONSUMPTION -> {
                if (d.getPowerKw() < 0) {
                    bad("A potencia nao pode ser negativa");
                }
                if (d.getPriority() < 1 || d.getPriority() > 5) {
                    bad("A prioridade tem de estar entre 1 e 5");
                }
                if (d.getDutyCycle() <= 0 || d.getDutyCycle() > 1) {
                    bad("O ciclo de utilizacao tem de estar entre 0 (exclusive) e 1");
                }
                checkHour(d.getUsageStartHour());
                checkHour(d.getUsageEndHour());
                if ((d.getUsageStartHour() == null) != (d.getUsageEndHour() == null)) {
                    bad("A janela precisa da hora de inicio e da hora de fim");
                }
            }
            case PRODUCTION -> {
                if (d.getCapacityKw() < 0) {
                    bad("A capacidade nao pode ser negativa");
                }
                if (d.getProductionType() == null) {
                    bad("O tipo de producao e obrigatorio (SOLAR, WIND ou GENERATOR)");
                }
            }
            case STORAGE -> {
                if (d.getCapacityKwh() <= 0) {
                    bad("A capacidade maxima tem de ser maior que zero");
                }
                if (d.getMinReserveKwh() < 0 || d.getMinReserveKwh() > d.getCapacityKwh()) {
                    bad("A reserva minima tem de estar entre 0 e a capacidade");
                }
                if (d.getStoredKwh() < 0 || d.getStoredKwh() > d.getCapacityKwh()) {
                    bad("A energia armazenada tem de estar entre 0 e a capacidade");
                }
                if (d.getChargeLimitKw() < 0 || d.getDischargeLimitKw() < 0) {
                    bad("Os limites de carga e descarga nao podem ser negativos");
                }
            }
        }
    }

    private void checkHour(Integer hour) {
        if (hour != null && (hour < 0 || hour > 24)) {
            bad("As horas da janela tem de estar entre 0 e 24");
        }
    }

    private void bad(String message) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
