package com.energia.coordinator;

public record NodeInput( String nodeId, int priority, double netKw,
                         double maxChargeKw, double maxDischargeKw)
{

}
