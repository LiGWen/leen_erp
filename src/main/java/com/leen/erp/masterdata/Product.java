package com.leen.erp.masterdata;

import com.leen.erp.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@Entity
@Table(name = "md_product", uniqueConstraints = @UniqueConstraint(name = "uk_product_sku", columnNames = {"tenant_id", "sku"}))
public class Product extends BaseEntity {
    @Column(nullable = false, length = 48)
    private String sku;

    @Column(nullable = false, length = 128)
    private String name;

    @Column(length = 64)
    private String category;

    @Column(length = 128)
    private String spec;

    @Column(length = 16)
    private String unit;

    /** GOODS / SERVICE */
    @Column(name = "product_type", nullable = false, length = 16)
    private String productType = "GOODS";

    @Column(name = "sale_price", nullable = false, precision = 18, scale = 2)
    private BigDecimal salePrice = BigDecimal.ZERO;

    @Column(name = "purchase_price", nullable = false, precision = 18, scale = 2)
    private BigDecimal purchasePrice = BigDecimal.ZERO;

    @Column(name = "standard_cost", nullable = false, precision = 18, scale = 4)
    private BigDecimal standardCost = BigDecimal.ZERO;

    @Column(name = "tax_rate", nullable = false, precision = 6, scale = 4)
    private BigDecimal taxRate = new BigDecimal("0.13");

    @Column(name = "safety_stock", nullable = false, precision = 18, scale = 4)
    private BigDecimal safetyStock = BigDecimal.ZERO;

    @Column(name = "max_stock", nullable = false, precision = 18, scale = 4)
    private BigDecimal maxStock = BigDecimal.ZERO;

    @Column(nullable = false, length = 16)
    private String status = "ACTIVE";

    @Column(length = 500)
    private String remark;
}
