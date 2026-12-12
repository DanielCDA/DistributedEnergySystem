package com.energia.coordinator;

import com.energia.common.AllocationType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.Setter;

/** Uma alocacao guardada na base de dados do Coordinator (registo de auditoria). */
@Entity
@Getter
@Setter
public class Allocation {

    @Id
    private String allocationId;

    private long planVersion;

    @Enumerated(EnumType.STRING)
    private AllocationType type;

    private String fromNodeId;
    private String toNodeId;
    private double powerKw;

    @Enumerated(EnumType.STRING)
    private AllocationStatus status;

    private String createdAt;
}