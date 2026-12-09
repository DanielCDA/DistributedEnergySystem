package com.energia.common;

public record PlanConfirmation(long planVersion, String nodeId, boolean accepted, String reason) {
}
