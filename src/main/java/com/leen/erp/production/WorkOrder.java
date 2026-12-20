package com.leen.erp.production;

import com.leen.erp.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "mfg_work_order", indexes = {
        @Index(name = "idx_wo_status", columnList = "status"),
        @Index(name = "idx_wo_bom", columnList = "bom_id")
})
public class WorkOrder extends BaseEntity {
    @Column(name = "order_no", nullable = false, length = 40)
    private String orderNo;

    @Column(name = "bom_id", nullable = false)
    private Long bomId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(nullable = false, length = 48)
    private String sku;

    @Column(name = "product_name", nullable = false, length = 128)
    private String productName;

    @Column(name = "planned_qty", nullable = false, precision = 18, scale = 4)
    private BigDecimal plannedQty;

    @Column(name = "completed_qty", nullable = false, precision = 18, scale = 4)
    private BigDecimal completedQty = BigDecimal.ZERO;

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    /** DRAFT / RELEASED / IN_PROGRESS / COMPLETED / CANCELLED */
    @Column(nullable = false, length = 16)
    private String status = "DRAFT";

    @Column(name = "planned_start")
    private LocalDate plannedStart;

    @Column(name = "planned_end")
    private LocalDate plannedEnd;

    @Column(name = "released_at")
    private LocalDateTime releasedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "completed_date")
    private LocalDate completedDate;

    @Column(name = "material_cost", nullable = false, precision = 18, scale = 2)
    private BigDecimal materialCost = BigDecimal.ZERO;

    @Column(length = 500)
    private String remark;
}
