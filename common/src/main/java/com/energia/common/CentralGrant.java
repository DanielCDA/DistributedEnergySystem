package com.energia.common;

/** Resposta da central a um pedido. */
public record CentralGrant(
        String requestId,
        String nodeId,
        double requestedKwh,
        double grantedKwh,
        double unmetKwh,
        double fromProductionKwh,
        double fromStorageKwh) {
}
