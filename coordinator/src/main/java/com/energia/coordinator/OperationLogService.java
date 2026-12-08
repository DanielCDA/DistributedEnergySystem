package com.energia.coordinator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import java.time.Instant;

@Service
public class OperationLogService {

    private static final Logger log = LoggerFactory.getLogger(OperationLogService.class);

    private final OperationLogRepository repository;

    public OperationLogService(OperationLogRepository repository) {
        this.repository = repository;
    }

    public void log(String kind, String nodeId, String details) {
        OperationLog entry = new OperationLog();
        entry.setCreatedAt(Instant.now().toString());
        entry.setKind(kind);
        entry.setNodeId(nodeId);
        entry.setDetails(details.length() > 480 ? details.substring(0, 480) : details);
        repository.save(entry);
        log.info("[{}] {} | {}", kind, nodeId, details);
    }
}
