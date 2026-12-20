package com.leen.erp.sales;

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
@Table(name = "sal_sales_order", indexes = {
        @Index(name = "idx_so_customer", columnList = "customer_id"),
        @Index(name = "idx_so_status", columnList = "status"),
        @Index(name = "idx_so_shipped", columnList = "shipped_date")
})
public class SalesOrder extends BaseEntity {
    @Column(name = "order_no", nullable = false, length = 40)
    private String orderNo;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "order_date", nullable = false)
    private LocalDate orderDate;

    @Column(name = "delivery_date")
    private LocalDate deliveryDate;

    /** DRAFT / CONFIRMED / SHIPPED / CANCELLED */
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

    @Column(name = "cost_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal costAmount = BigDecimal.ZERO;

    @Column(name = "gross_profit", nullable = false, precision = 18, scale = 2)
    private BigDecimal grossProfit = BigDecimal.ZERO;

    @Column(name = "settlement_days", nullable = false)
    private int settlementDays = 30;

    @Column(length = 64)
    private String salesperson;

    @Column(length = 500)
    private String remark;

    @Column(name = "confirmed_at")
    private LocalDateTime confirmedAt;

    @Column(name = "shipped_date")
    private LocalDate shippedDate;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;
}
