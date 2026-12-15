package com.energia.common;

/**
 * Tipos de alocacao de um plano.
 *
 * Toda a energia partilhada passa pelo Coordinator:
 *  - SURPLUS_TO_COORDINATOR: o no entrega o seu excedente ao Coordinator (de "no" para "coordinator");
 *  - COORDINATOR_SUPPLY: o Coordinator entrega energia dessa reserva a um no com defice ("coordinator" para "no");
 *  - BATTERY_CHARGE: o Coordinator manda carregar a bateria de um no com o excedente que sobrou.
 */
public enum AllocationType {
    SURPLUS_TO_COORDINATOR,
    COORDINATOR_SUPPLY,
    CENTRAL_SUPPLY,
    BATTERY_DISCHARGE,
    BATTERY_CHARGE,
    LOAD_SHEDDING,
    /** Modelo antigo (no para no). Ja nao e gerado; fica so para ler o historico guardado. */
    @Deprecated
    TRANSFER
}
