package com.leen.erp.finance;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PayableRepository extends JpaRepository<Payable, Long> {
    List<Payable> findAllByOrderByIdDesc();

    Optional<Payable> findBySourceTypeAndSourceId(String sourceType, Long sourceId);
}
