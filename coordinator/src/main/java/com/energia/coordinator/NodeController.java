package com.energia.coordinator;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;
import java.util.Map;

/** Gestao dos nos da rede: eliminar, readmitir e listar os eliminados. */
@RestController
@RequestMapping("/api/nodes")
public class NodeController {

    private final NodeRemovalService removal;

    public NodeController(NodeRemovalService removal) {
        this.removal = removal;
    }

    @DeleteMapping("/{nodeId}")
    public Map<String, Object> remove(@PathVariable String nodeId) {
        int cancelled = removal.remove(nodeId);
        return Map.of("nodeId", nodeId, "removed", true, "cancelledAllocations", cancelled);
    }

    @PostMapping("/{nodeId}/readmit")
    public Map<String, Object> readmit(@PathVariable String nodeId) {
        boolean wasRemoved = removal.readmit(nodeId);
        return Map.of("nodeId", nodeId, "readmitted", wasRemoved);
    }

    @GetMapping("/removed")
    public List<RemovedNode> removed() {
        return removal.list();
    }
}
