package com.energia.common;

import java.util.List;

/**
 * Fotografia completa do estado de um Consumer Node. E o payload dos eventos de telemetria.
 * Como e sempre o estado completo, perder um evento intermedio nao estraga nada.
 */
public record NodeSnapshot(
        String nodeId,
        int nodePriority,
        double simHour,
        double productionKw,
        double consumptionKw,
        double netKw,
        StorageInfo storage,
        List<DeviceInfo> devices) {

    public record StorageInfo(
            double storedKwh,
            double capacityKwh,
            double minReserveKwh,
            double maxChargeKw,
            double maxDischargeKw) {
    }

    public record DeviceInfo(
            Long id,
            String name,
            String type,
            String state,
            double effectiveKw,
            int priority) {
    }
}
