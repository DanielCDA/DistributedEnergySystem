package com.energia.common;

/** Nomes dos topicos Kafka (contrato partilhado por todos os componentes). */
public final class Topics {

    public static final String TELEMETRY = "energy.telemetry";
    public static final String MARKET = "energy.market";
    public static final String ALLOCATION = "energy.allocation";
    public static final String HEALTH = "energy.health";
    public static final String CENTRAL = "energy.central";

    private Topics() {
    }
}
