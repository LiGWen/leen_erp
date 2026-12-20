package com.leen.erp.sales;

import com.leen.erp.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@Entity
@Table(name = "sal_sales_order_line", indexes = @Index(name = "idx_so_line_order", columnList = "order_id"))
public class SalesOrderLine extends BaseEntity {
    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(nullable = false, length = 48)
    private String sku;

    @Column(name = "product_name", nullable = false, length = 128)
    private String productName;

    @Column(length = 16)
    private String unit;

    @Column(name = "product_type", nullable = false, length = 16)
    private String productType;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal quantity;

    /** 含税单价 */
    @Column(name = "unit_price", nullable = false, precision = 18, scale = 4)
    private BigDecimal unitPrice;

    @Column(name = "tax_rate", nullable = false, precision = 6, scale = 4)
    private BigDecimal taxRate;

    @Column(name = "net_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal netAmount;

    @Column(name = "tax_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal taxAmount;

    /** 含税金额 */
    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(name = "shipped_quantity", nullable = false, precision = 18, scale = 4)
    private BigDecimal shippedQuantity = BigDecimal.ZERO;
}
