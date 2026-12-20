package com.leen.erp.sales;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SalesOrderRepository extends JpaRepository<SalesOrder, Long> {
    List<SalesOrder> findAllByOrderByIdDesc();

    List<SalesOrder> findByCustomerIdOrderByIdDesc(Long customerId);

    List<SalesOrder> findByStatus(String status);
}
