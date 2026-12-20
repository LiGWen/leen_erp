package com.leen.erp.production;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WorkOrderRepository extends JpaRepository<WorkOrder, Long> {
    List<WorkOrder> findAllByOrderByIdDesc();

    List<WorkOrder> findByBomId(Long bomId);

    List<WorkOrder> findByStatus(String status);
}
