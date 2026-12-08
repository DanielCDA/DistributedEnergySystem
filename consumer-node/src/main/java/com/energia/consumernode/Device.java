package com.energia.consumernode;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.Setter;

/**
 * Dispositivo de um Consumer Node. Uma unica tabela para os tres tipos:
 * cada tipo usa so os seus campos.
 */
@Entity
@Getter
@Setter
public class Device {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @Enumerated(EnumType.STRING)
    private DeviceType type;

    @Enumerated(EnumType.STRING)
    private DeviceState state = DeviceState.ACTIVE;

    // ---- Consumo ----
    /** Potencia nominal em kW. */
    private double powerKw;
    /** 1 (baixa) a 5 (critica). Corta-se primeiro o de menor prioridade. */
    private int priority = 3;
    /** Janela de utilizacao em horas simuladas. Se ambos forem nulos, o perfil e continuo. */
    private Integer usageStartHour;
    private Integer usageEndHour;
    /** Fraccao do tempo, dentro da janela, em que o dispositivo realmente consome (0 a 1). */
    private double dutyCycle = 1.0;

    // ---- Producao ----
    @Enumerated(EnumType.STRING)
    private ProductionType productionType;
    /** Capacidade nominal em kW. */
    private double capacityKw;

    // ---- Armazenamento ----
    private double capacityKwh;
    private double storedKwh;
    private double minReserveKwh;
    private double chargeLimitKw;
    private double dischargeLimitKw;
}
