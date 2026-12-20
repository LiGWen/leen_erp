package com.leen.erp.finance;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ReceivableRepository extends JpaRepository<Receivable, Long> {
    List<Receivable> findAllByOrderByIdDesc();

    Optional<Receivable> findBySourceTypeAndSourceId(String sourceType, Long sourceId);

    List<Receivable> findByCustomerIdOrderByIdDesc(Long customerId);
}
