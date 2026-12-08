package com.energia.common;

/**
 * Relogio simulado partilhado. Todos os processos calculam a hora simulada a partir do
 * relogio real e do mesmo factor de aceleracao, por isso concordam sem trocar mensagens.
 *
 * secondsPerHour  segundos reais que correspondem a 1 hora simulada
 * fixedHour       se for >= 0, a hora fica fixa (util para demonstracoes); se for negativa, o relogio anda
 */
public class SimClock {

    private final double secondsPerHour;
    private volatile double fixedHour;

    public SimClock(double secondsPerHour, double fixedHour) {
        this.secondsPerHour = secondsPerHour;
        this.fixedHour = fixedHour;
    }

    /** Hora simulada do dia, entre 0 (inclusive) e 24 (exclusive). */
    public double hourOfDay() {
        double fixed = fixedHour;
        if (fixed >= 0) {
            return fixed;
        }
        return (realSeconds() / secondsPerHour) % 24.0;
    }

    /** Numero do tick actual (uma hora simulada). Muda a cada secondsPerHour segundos reais. */
    public long tickIndex() {
        return (long) Math.floor(realSeconds() / secondsPerHour);
    }

    public double secondsPerHour() {
        return secondsPerHour;
    }

    public double fixedHour() {
        return fixedHour;
    }

    public void setFixedHour(double hour) {
        this.fixedHour = hour;
    }

    private static double realSeconds() {
        return System.currentTimeMillis() / 1000.0;
    }
}
