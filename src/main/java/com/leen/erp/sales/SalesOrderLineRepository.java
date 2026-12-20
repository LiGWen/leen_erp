package com.leen.erp.sales;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SalesOrderLineRepository extends JpaRepository<SalesOrderLine, Long> {
    List<SalesOrderLine> findByOrderIdOrderByIdAsc(Long orderId);

    List<SalesOrderLine> findByOrderIdIn(List<Long> orderIds);

    void deleteByOrderId(Long orderId);
}
