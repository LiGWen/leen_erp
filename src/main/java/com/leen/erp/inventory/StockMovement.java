package com.leen.erp.inventory;

import com.leen.erp.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "inv_stock_movement", indexes = {
        @Index(name = "idx_movement_product", columnList = "product_id"),
        @Index(name = "idx_movement_time", columnList = "occurred_at")
})
public class StockMovement extends BaseEntity {
    @Column(name = "movement_no", nullable = false, length = 40)
    private String movementNo;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(name = "movement_type", nullable = false, length = 32)
    private String movementType;

    /** 带符号数量：入库为正，出库为负 */
    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal quantity;

    @Column(name = "before_qty", nullable = false, precision = 18, scale = 4)
    private BigDecimal beforeQty;

    @Column(name = "after_qty", nullable = false, precision = 18, scale = 4)
    private BigDecimal afterQty;

    @Column(name = "unit_cost", nullable = false, precision = 18, scale = 4)
    private BigDecimal unitCost = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "source_type", length = 32)
    private String sourceType;

    @Column(name = "source_id")
    private Long sourceId;

    @Column(name = "source_no", length = 64)
    private String sourceNo;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    @Column(length = 500)
    private String remark;
}
