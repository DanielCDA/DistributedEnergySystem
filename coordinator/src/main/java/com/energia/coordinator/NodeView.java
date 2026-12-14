package com.energia.coordinator;

import com.energia.common.NodeSnapshot;
import lombok.Getter;
import lombok.Setter;

/** Vista que o Coordinator tem de um Consumer Node: ultimo estado, ultima sequence e ultimo sinal de vida. */
@Getter
@Setter
public class NodeView {

    private final String nodeId;
    private volatile long lastSequence = -1;
    private volatile NodeSnapshot snapshot;
    private volatile long lastSeenMillis = System.currentTimeMillis();
    private volatile String status = "AVAILABLE";
    private volatile String lastClassification = "BALANCED";
    private volatile double lastAnnouncedKw = 0;

    public NodeView(String nodeId) {
        this.nodeId = nodeId;
    }
}
