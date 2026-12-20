package com.leen.erp.inventory;

import com.leen.erp.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "inv_stock_balance", uniqueConstraints = @UniqueConstraint(name = "uk_stock_product_warehouse", columnNames = {"tenant_id", "product_id", "warehouse_id"}),
        indexes = @Index(name = "idx_stock_product", columnList = "product_id"))
public class StockBalance extends BaseEntity {
    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal quantity = BigDecimal.ZERO;

    @Column(name = "locked_quantity", nullable = false, precision = 18, scale = 4)
    private BigDecimal lockedQuantity = BigDecimal.ZERO;

    @Column(name = "avg_cost", nullable = false, precision = 18, scale = 4)
    private BigDecimal avgCost = BigDecimal.ZERO;

    @Column(name = "last_movement_at")
    private LocalDateTime lastMovementAt;
}
