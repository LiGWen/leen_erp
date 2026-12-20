package com.leen.erp.inventory;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StockBalanceRepository extends JpaRepository<StockBalance, Long> {
    Optional<StockBalance> findByProductIdAndWarehouseId(Long productId, Long warehouseId);

    List<StockBalance> findByProductId(Long productId);

    List<StockBalance> findAllByOrderByIdAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from StockBalance b where b.productId = :productId and b.warehouseId = :warehouseId")
    Optional<StockBalance> findForUpdate(@Param("productId") Long productId, @Param("warehouseId") Long warehouseId);
}
