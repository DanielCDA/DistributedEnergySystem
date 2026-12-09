package com.energia.common;

public record AllocationItem( String allocationId,
                              AllocationType type,
                              String fromNodeId,
                              String toNodeId,
                              double powerKw) {
}
