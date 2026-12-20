package com.leen.erp.production;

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
@Table(name = "mfg_bom_line", indexes = @Index(name = "idx_bom_line_bom", columnList = "bom_id"))
public class BomLine extends BaseEntity {
    @Column(name = "bom_id", nullable = false)
    private Long bomId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(nullable = false, length = 48)
    private String sku;

    @Column(name = "product_name", nullable = false, length = 128)
    private String productName;

    @Column(length = 16)
    private String unit;

    /** 每生产 1 个成品所需的组件数量 */
    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal quantity;
}
