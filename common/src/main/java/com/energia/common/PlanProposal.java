package com.energia.common;

import java.util.List;

public record PlanProposal(long planVersion, String nodeId, List<AllocationItem> items) {
}
