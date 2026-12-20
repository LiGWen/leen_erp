package com.leen.erp.purchase;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PurchaseOrderLineRepository extends JpaRepository<PurchaseOrderLine, Long> {
    List<PurchaseOrderLine> findByOrderIdOrderByIdAsc(Long orderId);

    void deleteByOrderId(Long orderId);
}
