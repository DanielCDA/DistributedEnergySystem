package com.energia.consumernode;

/**
 * ACTIVE: ligado, disponivel ou activo.
 * INACTIVE: desligado ou inactivo.
 * UNAVAILABLE: indisponivel (avariado).
 * SHED: cortado por prioridade, por ordem do Coordinator (falta de energia). Volta a ACTIVE sozinho
 *       quando o Coordinator deixa de pedir o corte.
 */
public enum DeviceState {
    ACTIVE, INACTIVE, UNAVAILABLE, SHED
}
