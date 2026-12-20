package com.leen.erp.production;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BomLineRepository extends JpaRepository<BomLine, Long> {
    List<BomLine> findByBomIdOrderByIdAsc(Long bomId);

    List<BomLine> findByBomIdIn(List<Long> bomIds);

    void deleteByBomId(Long bomId);
}
