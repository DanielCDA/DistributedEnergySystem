package com.energia.coordinator;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;

public interface AllocationRepository extends JpaRepository<Allocation, String> {

    List<Allocation> findByPlanVersion(long planVersion);

    List<Allocation> findByStatusIn(Collection<AllocationStatus> statuses);
}