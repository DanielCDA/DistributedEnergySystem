package com.energia.consumernode;

/** Regras de perfil: quando um dispositivo consome e quanto produz em cada hora simulada. */
public final class ProfileRules {

    private ProfileRules() {
    }

    /** O dispositivo de consumo esta dentro da sua janela de utilizacao? */
    public static boolean inWindow(Device device, double hour) {
        Integer start = device.getUsageStartHour();
        Integer end = device.getUsageEndHour();
        if (start == null || end == null || start.equals(end)) {
            return true; // perfil continuo
        }
        if (start < end) {
            return hour >= start && hour < end;
        }
        return hour >= start || hour < end; // janela que passa a meia-noite
    }

    /** Fraccao da capacidade nominal que o equipamento produz a esta hora (0 a 1). */
    public static double productionFactor(ProductionType type, double hour) {
        if (type == null) {
            return 1.0;
        }
        return switch (type) {
            case SOLAR -> (hour >= 6 && hour <= 18) ? Math.sin(Math.PI * (hour - 6) / 12.0) : 0.0;
            case WIND -> 0.6;
            case GENERATOR -> 1.0;
        };
    }
}
