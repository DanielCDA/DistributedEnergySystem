package com.energia.common;

/** Constantes da simulacao. 1 tick = 1 hora simulada, por isso kWh = kW x TICK_HOURS. */
public final class Sim {

    public static final double TICK_HOURS = 1.0;
    public static final double EPSILON = 0.001;

    private Sim() {
    }

    public static double round3(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }
}
