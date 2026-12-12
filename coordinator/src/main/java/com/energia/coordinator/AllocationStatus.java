package com.energia.coordinator;

/** Estado de uma alocacao ao longo da sua vida. */
public enum AllocationStatus {

    /** Publicada, a espera das confirmacoes dos nos. */
    PROPOSED,

    /** Todos os nos envolvidos confirmaram. */
    CONFIRMED,

    /** Um no recusou o plano. */
    REJECTED,

    /** Substituida por um plano mais recente. */
    SUPERSEDED,

    /** Cancelada porque os nos nao confirmaram a tempo. */
    CANCELLED
}
