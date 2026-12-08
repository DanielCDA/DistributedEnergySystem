package com.energia.common;

/** Pedido de energia a Production and Reserve Central. */
public record CentralRequest(String requestId, String nodeId, double requestedKwh) {
}
