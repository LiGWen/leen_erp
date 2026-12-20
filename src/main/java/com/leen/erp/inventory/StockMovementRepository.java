package com.leen.erp.inventory;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {
    List<StockMovement> findTop1000ByOrderByIdDesc();

    List<StockMovement> findByOccurredAtAfterOrderByIdAsc(LocalDateTime from);

    List<StockMovement> findByProductIdAndMovementTypeInAndOccurredAtAfter(Long productId, List<String> types, LocalDateTime from);
}
