package com.leen.erp.purchase;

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
@Table(name = "pur_purchase_order", indexes = {
        @Index(name = "idx_po_supplier", columnList = "supplier_id"),
        @Index(name = "idx_po_status", columnList = "status")
})
public class PurchaseOrder extends BaseEntity {
    @Column(name = "order_no", nullable = false, length = 40)
    private String orderNo;

    @Column(name = "supplier_id", nullable = false)
    private Long supplierId;

    @Column(name = "order_date", nullable = false)
    private LocalDate orderDate;

    @Column(name = "expected_date")
    private LocalDate expectedDate;

    /** DRAFT / CONFIRMED / RECEIVED / CANCELLED */
    @Column(nullable = false, length = 16)
    private String status = "DRAFT";

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(name = "total_quantity", nullable = false, precision = 18, scale = 4)
    private BigDecimal totalQuantity = BigDecimal.ZERO;

    @Column(name = "net_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal netAmount = BigDecimal.ZERO;

    @Column(name = "tax_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "total_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "settlement_days", nullable = false)
    private int settlementDays = 30;

    @Column(length = 64)
    private String buyer;

    @Column(length = 500)
    private String remark;

    @Column(name = "confirmed_at")
    private LocalDateTime confirmedAt;

    @Column(name = "received_date")
    private LocalDate receivedDate;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;
}
